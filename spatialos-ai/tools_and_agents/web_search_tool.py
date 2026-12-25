from __future__ import annotations

import asyncio
import html
import re
from html.parser import HTMLParser
from typing import Any, Callable
from urllib.parse import urljoin

import httpx

from safety_guard.network_guard import NetworkGuard, NetworkSecurityError
from tools_and_agents.tool_contracts import ToolResult

_REDIRECT_STATUSES = frozenset({301, 302, 303, 307, 308})
_MAX_REDIRECT_HOPS = 3


class _HTMLTextExtractor(HTMLParser):
    """Extracts visible text from HTML while ignoring script/style blocks."""

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self._chunks: list[str] = []
        self._skip_depth: int = 0

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        if tag.lower() in {"script", "style", "noscript"}:
            self._skip_depth += 1

    def handle_endtag(self, tag: str) -> None:
        if tag.lower() in {"script", "style", "noscript"} and self._skip_depth > 0:
            self._skip_depth -= 1

    def handle_data(self, data: str) -> None:
        if self._skip_depth == 0 and data:
            self._chunks.append(data)

    def get_text(self) -> str:
        raw = " ".join(self._chunks)
        return re.sub(r"\s+", " ", html.unescape(raw)).strip()


def _default_ddgs_factory() -> Any:
    from ddgs import DDGS

    return DDGS()


def _strip_html(raw_html: str) -> str:
    parser = _HTMLTextExtractor()
    parser.feed(raw_html)
    parser.close()
    return parser.get_text()


class WebSearchTool:
    name: str = "web_search"
    description: str = (
        "Searches the public web using DuckDuckGo and optionally fetches "
        "SSRF-validated page text."
    )

    def __init__(
        self,
        network_guard: NetworkGuard,
        max_results: int = 4,
        max_fetch_bytes: int = 65536,
        timeout_sec: float = 10.0,
        ddgs_factory: Callable[[], Any] | None = None,
        http_client: httpx.AsyncClient | None = None,
    ) -> None:
        self._network_guard = network_guard
        self._max_results = max(1, int(max_results))
        self._max_fetch_bytes = max(1, int(max_fetch_bytes))
        self._timeout_sec = float(timeout_sec)
        self._ddgs_factory = ddgs_factory or _default_ddgs_factory
        self._http_client = http_client

    def _run_ddgs_search(self, query: str) -> list[dict[str, Any]]:
        client = self._ddgs_factory()
        if hasattr(client, "__enter__") and hasattr(client, "__exit__"):
            with client as ddgs_ctx:
                raw_results = ddgs_ctx.text(query, max_results=self._max_results)
        else:
            raw_results = client.text(query, max_results=self._max_results)
        return list(raw_results or [])

    async def run(self, query: str, **kwargs: Any) -> ToolResult:
        clean_query = (query or "").strip()
        if not clean_query:
            return ToolResult(
                tool_name=self.name,
                success=False,
                summary="Empty web search query.",
                error="Query cannot be empty.",
            )

        try:
            raw_results = await asyncio.to_thread(self._run_ddgs_search, clean_query)
        except Exception as exc:
            return ToolResult(
                tool_name=self.name,
                success=False,
                summary=f"Web search failed: {exc}",
                error=str(exc),
            )

        safe_results: list[dict[str, str]] = []
        blocked_urls: list[str] = []
        sources: list[str] = []

        for item in raw_results:
            if not isinstance(item, dict):
                continue
            raw_url = str(item.get("href") or item.get("url") or "").strip()
            if not raw_url:
                continue
            try:
                validated_url = self._network_guard.validate_url(raw_url)
            except NetworkSecurityError:
                blocked_urls.append(raw_url)
                continue

            title = str(item.get("title") or "").strip()
            snippet = str(item.get("body") or item.get("snippet") or "").strip()
            safe_results.append(
                {
                    "title": title,
                    "url": validated_url,
                    "snippet": snippet,
                }
            )
            if validated_url not in sources:
                sources.append(validated_url)
            if len(safe_results) >= self._max_results:
                break

        if kwargs.get("fetch_top") and safe_results:
            top_url = safe_results[0]["url"]
            try:
                safe_results[0]["page_text"] = await self.fetch_page_text(top_url)
            except Exception as exc:
                safe_results[0]["fetch_error"] = str(exc)

        if not safe_results:
            err_msg = (
                "All search result URLs were blocked by NetworkGuard."
                if blocked_urls
                else "No public web results found."
            )
            return ToolResult(
                tool_name=self.name,
                success=not bool(blocked_urls),
                summary=err_msg,
                data={"results": [], "blocked_count": len(blocked_urls)},
                sources=[],
                error=err_msg if blocked_urls else None,
            )

        summary_lines = [
            f"- {entry['title'] or entry['url']}: {entry['snippet']} ({entry['url']})"
            for entry in safe_results
        ]
        return ToolResult(
            tool_name=self.name,
            success=True,
            summary="\n".join(summary_lines),
            data={"results": safe_results, "blocked_count": len(blocked_urls)},
            sources=sources,
        )

    async def fetch_page_text(self, url: str) -> str:
        current_url = self._network_guard.validate_url(url)
        owns_client = self._http_client is None
        client = (
            self._http_client
            if self._http_client is not None
            else httpx.AsyncClient(timeout=self._timeout_sec, follow_redirects=False)
        )

        try:
            response: httpx.Response | None = None
            for hop in range(_MAX_REDIRECT_HOPS + 1):
                current_url = self._network_guard.validate_url(current_url)
                response = await client.get(current_url, follow_redirects=False)
                if response.status_code in _REDIRECT_STATUSES:
                    location = response.headers.get("location") or response.headers.get("Location")
                    if not location:
                        raise NetworkSecurityError(
                            f"Redirect response ({response.status_code}) missing Location header."
                        )
                    if hop >= _MAX_REDIRECT_HOPS:
                        raise NetworkSecurityError(
                            f"Exceeded maximum redirect hops ({_MAX_REDIRECT_HOPS})."
                        )
                    next_url = urljoin(current_url, location.strip())
                    current_url = self._network_guard.validate_url(next_url)
                    continue
                break

            assert response is not None
            response.raise_for_status()
            raw_bytes = response.content[: self._max_fetch_bytes]
            encoding = response.encoding or "utf-8"
            decoded = raw_bytes.decode(encoding, errors="replace")
            content_type = (response.headers.get("content-type") or "").lower()
            if "html" in content_type or "<html" in decoded.lower() or "<body" in decoded.lower():
                return _strip_html(decoded)
            return re.sub(r"\s+", " ", decoded).strip()
        finally:
            if owns_client:
                await client.aclose()
