from __future__ import annotations

from pathlib import Path

from memory_system import ExplicitMemoryPlugin, MemoryRepository, SaveIntentGuard
from safety_guard.path_guard import PathGuard
from schemas.plugin_contracts import MemoryPlugin


def _build_memory_plugin(data_dir: Path) -> ExplicitMemoryPlugin:
    guard = PathGuard(allowed_roots=[data_dir])
    repo = MemoryRepository(db_path=data_dir / "memory_test.db", path_guard=guard)
    return ExplicitMemoryPlugin(repository=repo, guard=SaveIntentGuard())


def test_normal_and_interrogative_utterances_never_write(tmp_path: Path) -> None:
    plugin = _build_memory_plugin(tmp_path)
    assert isinstance(plugin, MemoryPlugin)

    non_save_utterances = [
        "",
        "   ",
        "what RAM is this?",
        "my laptop has 16GB",
        "What is this component on the motherboard?",
        "How do I upgrade DDR5 RAM?",
        "The manual tells you to save it before rebooting.",
        "Tell me if I should remember this for later",
        "Should I save this file?",
        "Can you remember this?",
        "Hey spatial, can you remember this",
        "Does the guide say to save it?",
        "Save this",
        "Remember this:",
        "Hey spatial please note this down",
    ]

    for utt in non_save_utterances:
        assert plugin.is_explicit_save_intent(utt) is False, f"Unexpected save intent: {utt!r}"
        res = plugin.save_explicit(utt)
        assert res.saved is False, f"Unexpected DB write for: {utt!r}"
        assert res.item is None

    assert plugin.list_recent() == []


def test_anchored_explicit_commands_write_and_recall(tmp_path: Path) -> None:
    plugin = _build_memory_plugin(tmp_path)

    r1 = plugin.save_explicit(
        "Remember this: motherboard torque spec is 12 Nm",
        tags=["torque", "repair"],
    )
    assert r1.saved is True
    assert r1.item is not None
    assert r1.item.content == "motherboard torque spec is 12 Nm"

    r2 = plugin.save_explicit(
        "Hey spatial, please note this down: locker pin is 8492",
        tags=["pin"],
    )
    assert r2.saved is True
    assert r2.item is not None
    assert r2.item.content == "locker pin is 8492"

    r3 = plugin.save_explicit(
        "Save it",
        explicit_content="Primary test bench IP is 10.20.30.40",
    )
    assert r3.saved is True
    assert r3.item is not None
    assert r3.item.content == "Primary test bench IP is 10.20.30.40"

    r4 = plugin.save_explicit("Store this in memory: slot A uses DDR5-5600 SO-DIMM")
    assert r4.saved is True
    assert r4.item is not None
    assert "DDR5-5600" in r4.item.content

    r5 = plugin.save_explicit("Remember that the battery header is top-left")
    assert r5.saved is True
    assert r5.item is not None
    assert r5.item.content == "the battery header is top-left"

    r6 = plugin.save_explicit("save it — laptop uses DDR4 SO-DIMM")
    assert r6.saved is True
    assert r6.item is not None
    assert r6.item.content == "laptop uses DDR4 SO-DIMM"

    r7 = plugin.save_explicit("remember this: thermal paste is 4W/mK")
    assert r7.saved is True
    assert r7.item is not None
    assert r7.item.content == "thermal paste is 4W/mK"

    recent = plugin.list_recent(limit=10)
    assert len(recent) == 7
    assert recent[0].id == r7.item.id

    search_res = plugin.recall("torque spec motherboard", top_k=3)
    assert len(search_res.items) >= 1
    assert search_res.items[0].content == "motherboard torque spec is 12 Nm"
    assert search_res.scores[0] > 0.0

    thermal_res = plugin.recall("thermal paste", top_k=3)
    assert len(thermal_res.items) >= 1
    assert "4W/mK" in thermal_res.items[0].content

    # Even with explicit_content, an interrogative must NOT write
    blocked = plugin.save_explicit("Should I save this?", explicit_content="secret")
    assert blocked.saved is False
    assert len(plugin.list_recent(limit=10)) == 7

    # Delete lifecycle
    assert plugin.delete_item(r1.item.id) is True
    assert plugin.delete_item(999_999) is False
    assert len(plugin.list_recent(limit=10)) == 6
