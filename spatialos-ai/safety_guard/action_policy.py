from __future__ import annotations


class PolicyViolationError(ValueError):
    """Raised when an agent action violates tool allowlist, hop limit, or payload bounds."""


class ActionPolicy:
    """Enforces bounded tool hops, tool allowlists, and query size limits."""

    DEFAULT_ALLOWED_TOOLS: frozenset[str] = frozenset(
        {"rag_search", "capture_search", "web_search", "memory_recall", "memory_save"}
    )

    def __init__(
        self,
        allowed_tools: set[str] | None = None,
        max_tool_hops: int = 3,
        max_query_chars: int = 2000,
    ) -> None:
        if max_tool_hops < 1:
            raise ValueError("max_tool_hops must be >= 1.")
        if max_query_chars < 1:
            raise ValueError("max_query_chars must be >= 1.")

        self.allowed_tools: set[str] = (
            set(allowed_tools) if allowed_tools is not None else set(self.DEFAULT_ALLOWED_TOOLS)
        )
        self.max_tool_hops = max_tool_hops
        self.max_query_chars = max_query_chars

    def validate_tool_call(self, tool_name: str, hop_index: int, query_text: str) -> None:
        if tool_name not in self.allowed_tools:
            raise PolicyViolationError(
                f"Tool '{tool_name}' is not in allowed tools: {sorted(self.allowed_tools)}"
            )
        if hop_index < 0 or hop_index >= self.max_tool_hops:
            raise PolicyViolationError(
                f"Tool hop index {hop_index} exceeds max_tool_hops={self.max_tool_hops}."
            )
        if not isinstance(query_text, str) or not query_text.strip():
            raise PolicyViolationError("Tool query_text must be a non-empty string.")
        if len(query_text) > self.max_query_chars:
            raise PolicyViolationError(
                f"Tool query_text length {len(query_text)} exceeds limit {self.max_query_chars}."
            )
