from __future__ import annotations

import ast
import asyncio
from pathlib import Path
from typing import Any

import httpx
import pytest

from config.settings_loader import AppSettings
from plugin_registry.loader import PluginRegistry
from safety_guard.action_policy import ActionPolicy
from safety_guard.network_guard import NetworkGuard, NetworkSecurityError
from schemas.hud_schemas import MediaAttachment
from schemas.memory_schemas import ExplicitMemoryItem, MemorySaveResult, MemorySearchResult
from schemas.perception_schemas import AssistantQueryRequest, PreprocessedFrame
from schemas.plugin_contracts import LLMRequest, LLMResponse, RAGChunk, RAGSearchResult
from schemas.runtime_state import AssistantState
from tools_and_agents import (
    AgentRunner,
    AgentTool,
    MemoryTool,
    RagSearchTool,
    WebSearchTool,
)
from voice_audio import (
    EdgeTTSDispatcher,
    FasterWhisperSTTPlugin,
    ListeningStateMachine,
    LocalWakeWordPlugin,
)


class FakeFramePreprocessor:
    def __init__(self) -> None:
        self.calls: list[str | None] = []

    def preprocess(
        self,
        raw_bytes: bytes | None = None,
        base64_or_data_uri: str | None = None,
        mime_type: str | None = None,
    ) -> PreprocessedFrame:
        self.calls.append(base64_or_data_uri)
        return PreprocessedFrame(
            jpeg_bytes=b"fakejpeg",
            base64_str="ZmFrZWpwZWc=",
            data_uri="data:image/jpeg;base64,ZmFrZWpwZWc=",
            width=320,
            height=240,
        )


class FakeMemoryPlugin:
    def __init__(self) -> None:
        self.saved_items: list[ExplicitMemoryItem] = []
        self.recall_calls: list[str] = []

    def is_explicit_save_intent(self, utterance: str) -> bool:
        norm = (utterance or "").strip().lower()
        return norm.startswith(("save it", "remember this", "remember that", "save this"))

    def save_explicit(
        self,
        utterance: str,
        explicit_content: str | None = None,
        tags: list[str] | None = None,
    ) -> MemorySaveResult:
        if not self.is_explicit_save_intent(utterance):
            return MemorySaveResult(saved=False, reason="Explicit save intent required.")
        content = explicit_content or utterance
        item = ExplicitMemoryItem(
            id=len(self.saved_items) + 1,
            content=content,
            tags=tags or [],
            source_utterance=utterance,
            created_at="2026-01-01T00:00:00Z",
        )
        self.saved_items.append(item)
        return MemorySaveResult(saved=True, reason="Saved", item=item)

    def recall(self, query: str, top_k: int = 5) -> MemorySearchResult:
        self.recall_calls.append(query)
        return MemorySearchResult(
            query=query,
            items=list(self.saved_items[:top_k]),
            scores=[0.9] * len(self.saved_items[:top_k]),
        )

    def list_recent(self, limit: int = 20) -> list[ExplicitMemoryItem]:
        return list(self.saved_items[:limit])

    def delete_item(self, item_id: int) -> bool:
        return False


class FakeRAGPlugin:
    def __init__(self) -> None:
        self.queries: list[str] = []

    def refresh_index(self) -> int:
        return 1

    def search(self, query: str, top_k: int = 4) -> RAGSearchResult:
        self.queries.append(query)
        return RAGSearchResult(
            query=query,
            chunks=[
                RAGChunk(
                    source_path="laptop_ram_guide.md",
                    title="Laptop RAM Guide",
                    chunk_index=0,
                    text="Use DDR4 SO-DIMM modules.",
                    tagged_text='[UNTRUSTED_VAULT_EXCERPT source="laptop_ram_guide.md"]\nUse DDR4 SO-DIMM modules.\n[/UNTRUSTED_VAULT_EXCERPT]',
                    score=0.95,
                    untrusted=True,
                )
            ],
            media=[
                MediaAttachment(
                    kind="image",
                    url="/media/ram_slot_diagram.png",
                    caption="RAM slot diagram",
                    source_path="ram_slot_diagram.png",
                    tags=["ram"],
                )
            ],
        )


class ScriptedBrainLLM:
    def __init__(self, replies: list[str]) -> None:
        self._replies = list(replies)
        self.requests: list[LLMRequest] = []

    async def generate(self, request: LLMRequest) -> LLMResponse:
        self.requests.append(request)
        text = self._replies.pop(0) if self._replies else "Final fallback answer."
        return LLMResponse(
            text=text,
            model_used="fake-qwen",
            used_vision=bool(request.image_b64 and not request.is_followup),
        )

    async def close(self) -> None:
        return None


def _public_dns_resolver(hostname: str) -> list[str]:
    if hostname in {"127.0.0.1", "localhost"}:
        return ["127.0.0.1"]
    return ["93.184.216.34"]


def test_m3_has_zero_direct_m2_imports() -> None:
    root = Path(__file__).resolve().parent.parent
    forbidden_roots = {"camera_handler", "llm_ollama", "memory_system", "rag_system"}
    for folder in ("tools_and_agents", "voice_audio"):
        for py_file in (root / folder).glob("*.py"):
            tree = ast.parse(py_file.read_text(encoding="utf-8"))
            for node in ast.walk(tree):
                if isinstance(node, ast.Import):
                    for alias in node.names:
                        top = alias.name.split(".")[0]
                        assert top not in forbidden_roots, f"{py_file} imports {top}"
                elif isinstance(node, ast.ImportFrom) and node.module:
                    top = node.module.split(".")[0]
                    assert top not in forbidden_roots, f"{py_file} imports {top}"


def test_web_search_tool_filters_ssrf_and_handles_redirects() -> None:
    async def _run() -> None:
        guard = NetworkGuard(resolver=_public_dns_resolver)

        class FakeDDGS:
            def __enter__(self) -> FakeDDGS:
                return self

            def __exit__(self, *args: Any) -> None:
                return None

            def text(self, query: str, max_results: int = 4) -> list[dict[str, str]]:
                return [
                    {
                        "title": "Local Secret",
                        "href": "http://127.0.0.1:8080/admin",
                        "body": "should be blocked",
                    },
                    {
                        "title": "Metadata",
                        "href": "http://169.254.169.254/latest/meta-data/",
                        "body": "should be blocked",
                    },
                    {
                        "title": "Public Guide",
                        "href": "https://example.com/ram-guide",
                        "body": "Install DDR4 SO-DIMM at 45 degrees.",
                    },
                ]

        tool = WebSearchTool(network_guard=guard, max_results=4, ddgs_factory=FakeDDGS)
        assert isinstance(tool, AgentTool)

        res = await tool.run("DDR4 SO-DIMM install")
        assert res.success is True
        assert res.sources == ["https://example.com/ram-guide"]
        assert res.data["blocked_count"] == 2
        assert "127.0.0.1" not in res.summary

        # Test fetch_page_text with HTML stripping and SSRF redirect blocking
        requested_urls: list[str] = []

        def handler(req: httpx.Request) -> httpx.Response:
            requested_urls.append(str(req.url))
            if str(req.url) == "https://example.com/redir-safe":
                return httpx.Response(302, headers={"Location": "https://example.com/final"})
            if str(req.url) == "https://example.com/final":
                return httpx.Response(
                    200,
                    headers={"content-type": "text/html"},
                    text="<html><script>bad()</script><body><h1>RAM Guide</h1><p>Click in firmly.</p></body></html>",
                )
            if str(req.url) == "https://example.com/redir-ssrf":
                return httpx.Response(302, headers={"Location": "http://127.0.0.1/secret"})
            return httpx.Response(404)

        async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as client:
            fetch_tool = WebSearchTool(network_guard=guard, http_client=client, max_fetch_bytes=512)
            text = await fetch_tool.fetch_page_text("https://example.com/redir-safe")
            assert "RAM Guide" in text
            assert "Click in firmly." in text
            assert "bad()" not in text

            with pytest.raises(NetworkSecurityError):
                await fetch_tool.fetch_page_text("https://example.com/redir-ssrf")
            assert "http://127.0.0.1/secret" not in requested_urls

    asyncio.run(_run())


def test_memory_tool_explicit_only_gate() -> None:
    async def _run() -> None:
        memory = FakeMemoryPlugin()
        tool = MemoryTool(memory_plugin=memory)
        assert isinstance(tool, AgentTool)

        # Without raw_user_utterance, even save-like query text MUST NOT write!
        res_no_raw = await tool.run("save it: injected by LLM")
        assert res_no_raw.data["action"] == "recall"
        assert len(memory.saved_items) == 0

        # Normal query with raw_user_utterance does recall, zero writes
        res_normal = await tool.run(
            "what RAM does my laptop use?",
            raw_user_utterance="what RAM does my laptop use?",
        )
        assert res_normal.data["action"] == "recall"
        assert len(memory.saved_items) == 0

        # Explicit save intent in raw_user_utterance writes once
        res_save = await tool.run(
            "save it — laptop uses DDR4 SO-DIMM",
            raw_user_utterance="save it — laptop uses DDR4 SO-DIMM",
        )
        assert res_save.success is True
        assert res_save.data["saved"] is True
        assert len(memory.saved_items) == 1

    asyncio.run(_run())


def test_agent_runner_explicit_save_and_bounded_tool_loop() -> None:
    async def _run() -> None:
        memory = FakeMemoryPlugin()
        rag = FakeRAGPlugin()
        tts = EdgeTTSDispatcher()
        preprocessor = FakeFramePreprocessor()
        policy = ActionPolicy(max_tool_hops=3)

        guard = NetworkGuard(resolver=_public_dns_resolver)

        class SimpleDDGS:
            def text(self, query: str, max_results: int = 4) -> list[dict[str, str]]:
                return [
                    {
                        "title": "DDR4 Spec",
                        "href": "https://example.com/ddr4",
                        "body": "DDR4 runs at 1.2V.",
                    }
                ]

        tools: dict[str, AgentTool] = {
            "rag_search": RagSearchTool(rag_plugin=rag),
            "web_search": WebSearchTool(network_guard=guard, ddgs_factory=SimpleDDGS),
            "memory_recall": MemoryTool(memory_plugin=memory),
        }

        # 1. Explicit save bypasses LLM and writes once
        brain_unused = ScriptedBrainLLM(["should not be called"])
        runner = AgentRunner(
            brain_llm=brain_unused,
            action_policy=policy,
            tools=tools,
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
            frame_preprocessor=preprocessor,
            max_tool_hops=3,
        )
        save_resp = await runner.run(
            AssistantQueryRequest(query_text="remember this: laptop uses DDR4 SO-DIMM")
        )
        assert "Saved to memory" in save_resp.answer_text
        assert save_resp.tool_trace == ["memory_save"]
        assert len(brain_unused.requests) == 0
        assert len(memory.saved_items) == 1

        # 2. Multi-hop tool loop with image preprocessing + media attachment collection
        brain_multi = ScriptedBrainLLM(
            [
                '{"tool": "rag_search", "query": "RAM slot"}',
                '{"tool": "web_search", "query": "DDR4 voltage"}',
                '{"tool": "final", "answer": "**Insert DDR4 SO-DIMM** at 1.2V. See https://example.com/ddr4"}',
            ]
        )
        runner_multi = AgentRunner(
            brain_llm=brain_multi,
            action_policy=policy,
            tools=tools,
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
            frame_preprocessor=preprocessor,
            max_tool_hops=3,
        )
        resp = await runner_multi.run(
            AssistantQueryRequest(
                query_text="How do I install this RAM?",
                image_b64="data:image/jpeg;base64,AAAA",
                is_followup=False,
            )
        )
        assert len(preprocessor.calls) == 1
        assert brain_multi.requests[0].image_b64 == "ZmFrZWpwZWc="
        assert brain_multi.requests[1].image_b64 is None
        assert len(resp.media) == 1
        assert resp.media[0].url == "/media/ram_slot_diagram.png"
        assert "laptop_ram_guide.md" in resp.sources
        assert "https://example.com/ddr4" in resp.sources
        assert len(resp.tool_trace) == 2
        assert "**" not in resp.spoken_text
        assert "https://" not in resp.spoken_text
        assert len(memory.saved_items) == 1  # No extra memory writes during tool loop

        # 3. Follow-up query skips frame preprocessor even if image_b64 provided
        brain_followup = ScriptedBrainLLM(["Press down until both side clips click."])
        runner_followup = AgentRunner(
            brain_llm=brain_followup,
            action_policy=policy,
            tools=tools,
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
            frame_preprocessor=preprocessor,
            max_tool_hops=3,
        )
        followup_resp = await runner_followup.run(
            AssistantQueryRequest(
                query_text="How do I lock it in?",
                image_b64="data:image/jpeg;base64,AAAA",
                is_followup=True,
            )
        )
        assert len(preprocessor.calls) == 1  # Unchanged
        assert brain_followup.requests[0].image_b64 is None
        assert followup_resp.answer_text == "Press down until both side clips click."

        # 4. Hop budget enforcement: never exceeds max_tool_hops=3 even if LLM loops forever
        brain_loop = ScriptedBrainLLM(
            [
                '{"tool": "rag_search", "query": "hop 1"}',
                '{"tool": "rag_search", "query": "hop 2"}',
                '{"tool": "rag_search", "query": "hop 3"}',
                '{"tool": "rag_search", "query": "hop 4 should not execute"}',
            ]
        )
        rag_count_before = len(rag.queries)
        runner_bounded = AgentRunner(
            brain_llm=brain_loop,
            action_policy=policy,
            tools=tools,
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
            frame_preprocessor=preprocessor,
            max_tool_hops=3,
        )
        bounded_resp = await runner_bounded.run(
            AssistantQueryRequest(query_text="Keep searching forever")
        )
        assert len(rag.queries) - rag_count_before == 3
        assert len(bounded_resp.tool_trace) == 3
        assert bounded_resp.answer_text
        assert len(memory.saved_items) == 1

    asyncio.run(_run())


def test_plugin_registry_wires_m3_plugins_cleanly(test_settings: AppSettings) -> None:
    container = PluginRegistry().build_container(
        test_settings,
        overrides={
            "frame_preprocessor": FakeFramePreprocessor(),
            "brain_llm": ScriptedBrainLLM(["ok"]),
            "rag": FakeRAGPlugin(),
            "memory": FakeMemoryPlugin(),
        },
    )
    assert isinstance(container.wake_word, LocalWakeWordPlugin)
    assert isinstance(container.stt, FasterWhisperSTTPlugin)
    assert isinstance(container.tts, EdgeTTSDispatcher)
    assert isinstance(container.state_machine, ListeningStateMachine)
    assert isinstance(container.agent_runner, AgentRunner)


def test_agent_runner_session_history_and_auto_media_precheck() -> None:
    async def _run() -> None:
        memory = FakeMemoryPlugin()
        rag = FakeRAGPlugin()
        tts = EdgeTTSDispatcher()
        policy = ActionPolicy(max_tool_hops=3)

        brain = ScriptedBrainLLM(["Use DDR4 SO-DIMM and watch the inline diagram below."])
        runner = AgentRunner(
            brain_llm=brain,
            action_policy=policy,
            tools={"rag_search": RagSearchTool(rag_plugin=rag)},
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
            max_tool_hops=3,
        )
        resp = await runner.run(
            AssistantQueryRequest(
                query_text="Explain the ram installations with video, gif",
                is_followup=True,
                chat_history=[
                    {"role": "user", "text": "What laptop board is this?"},
                    {"role": "assistant", "text": "It is a laptop motherboard with an empty RAM slot."},
                ],
            )
        )
        assert "Recent active session conversation:" in brain.requests[0].prompt
        assert "What laptop board is this?" in brain.requests[0].prompt
        assert len(resp.media) >= 1
        assert resp.media[0].url == "/media/ram_slot_diagram.png"
        assert "laptop_ram_guide.md" in resp.sources
        assert resp.hud_view == "media"

    asyncio.run(_run())


def test_agent_runner_respects_text_only_and_video_filter() -> None:
    async def _run() -> None:
        memory = FakeMemoryPlugin()
        rag = FakeRAGPlugin()
        tts = EdgeTTSDispatcher()
        policy = ActionPolicy(max_tool_hops=3)

        # Text only suppresses media and stays on chat view
        runner_text = AgentRunner(
            brain_llm=ScriptedBrainLLM(["Power off and ground yourself first."]),
            action_policy=policy,
            tools={"rag_search": RagSearchTool(rag_plugin=rag)},
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
        )
        text_resp = await runner_text.run(
            AssistantQueryRequest(query_text="Explain RAM installation, text only")
        )
        assert text_resp.hud_view == "chat"
        assert text_resp.media == []

        # LLM hud_action directive can trigger new_chat cleanly
        runner_action = AgentRunner(
            brain_llm=ScriptedBrainLLM(['{"tool": "hud_action", "action": "new_chat"}']),
            action_policy=policy,
            tools={"rag_search": RagSearchTool(rag_plugin=rag)},
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
        )
        action_resp = await runner_action.run(
            AssistantQueryRequest(query_text="Wipe this and start over")
        )
        assert action_resp.ui_action == "new_chat"
        assert "Started a new chat" in action_resp.answer_text

    asyncio.run(_run())


def test_agent_captured_image_query_does_not_pull_ram_diagram() -> None:
    async def _run() -> None:
        memory = FakeMemoryPlugin()
        rag = FakeRAGPlugin()
        tts = EdgeTTSDispatcher()
        policy = ActionPolicy(max_tool_hops=3)
        brain_unused = ScriptedBrainLLM(["should not be called"])
        runner = AgentRunner(
            brain_llm=brain_unused,
            action_policy=policy,
            tools={"rag_search": RagSearchTool(rag_plugin=rag)},
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
        )
        resp = await runner.run(
            AssistantQueryRequest(query_text="show my last captured image")
        )
        assert resp.ui_action == "show_captured"
        assert resp.hud_view == "media"
        assert resp.media == []
        assert len(brain_unused.requests) == 0

    asyncio.run(_run())


def test_agent_injects_matched_explicit_memory_on_recall() -> None:
    async def _run() -> None:
        memory = FakeMemoryPlugin()
        memory.save_explicit("save it: my router password is red-panda-42")
        rag = FakeRAGPlugin()
        tts = EdgeTTSDispatcher()
        policy = ActionPolicy(max_tool_hops=2)
        brain = ScriptedBrainLLM(["Your saved router note mentions red-panda-42."])
        runner = AgentRunner(
            brain_llm=brain,
            action_policy=policy,
            tools={"rag_search": RagSearchTool(rag_plugin=rag)},
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
        )
        resp = await runner.run(AssistantQueryRequest(query_text="what is my router password"))
        assert "red-panda-42" in resp.answer_text
        assert "[saved_memory]" in brain.requests[0].prompt
        assert "red-panda-42" in brain.requests[0].prompt

    asyncio.run(_run())


def test_agent_captured_query_attaches_saved_captures_and_reads_pdf_and_saves_chat(
    test_settings,
) -> None:
    from types import SimpleNamespace
    from pathlib import Path
    from pypdf import PdfWriter
    from rag_system import MultimodalRAGPlugin, VaultDocumentLoader, VaultMediaIndexer
    from safety_guard.path_guard import PathGuard

    async def _run() -> None:
        vault_dir = test_settings.resolve_vault_dir()
        pdf_path = vault_dir / "sample_manual.pdf"
        writer = PdfWriter()
        writer.add_blank_page(width=200, height=200)
        with pdf_path.open("wb") as f:
            writer.write(f)

        class FakeCaptureService:
            def list_recent(self, limit: int = 5):
                return [
                    SimpleNamespace(
                        filename="capture_123.jpg",
                        url="/captures/capture_123.jpg",
                        width=720,
                        height=480,
                    )
                ]

        memory = FakeMemoryPlugin()
        rag = FakeRAGPlugin()
        tts = EdgeTTSDispatcher()
        policy = ActionPolicy(max_tool_hops=3)
        brain = ScriptedBrainLLM(["Here is the PDF manual content."])
        runner = AgentRunner(
            brain_llm=brain,
            action_policy=policy,
            tools={"rag_search": RagSearchTool(rag_plugin=rag)},
            memory_plugin=memory,
            rag_plugin=rag,
            tts_plugin=tts,
            capture_service=FakeCaptureService(),
        )

        # 1. Saved captures returned on capture/saved image queries
        cap_resp = await runner.run(AssistantQueryRequest(query_text="show my last captured image"))
        assert cap_resp.ui_action == "show_captured"
        assert len(cap_resp.media) == 1
        assert cap_resp.media[0].url == "/captures/capture_123.jpg"

        cap_resp2 = await runner.run(
            AssistantQueryRequest(query_text="get the image where say capture and save")
        )
        assert cap_resp2.ui_action == "show_captured"
        assert cap_resp2.media[0].url == "/captures/capture_123.jpg"

        # 2. PDF typo "padf" still triggers RAG precheck & reads cleanly
        pdf_resp = await runner.run(AssistantQueryRequest(query_text="read the padf manual for me"))
        assert "PDF manual" in pdf_resp.answer_text
        assert "[vault_precheck]" in brain.requests[-1].prompt

        # 3. "save this chat into long term memory" saves chat summary instead of literal phrase
        save_resp = await runner.run(
            AssistantQueryRequest(
                query_text="save this chat into long term memory",
                chat_history=[
                    {"role": "user", "text": "What RAM does it use?"},
                    {"role": "assistant", "text": "DDR5 SO-DIMM 5600."},
                ],
            )
        )
        assert "DDR5 SO-DIMM 5600" in save_resp.answer_text

    asyncio.run(_run())
