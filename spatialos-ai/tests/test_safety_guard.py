from __future__ import annotations

import os
import subprocess
from pathlib import Path

import pytest

from safety_guard import (
    ActionPolicy,
    NetworkGuard,
    NetworkSecurityError,
    PathGuard,
    PathSecurityError,
    PolicyViolationError,
)


def test_path_guard_allows_files_inside_roots(tmp_workspace_dirs: tuple[Path, Path]) -> None:
    vault_dir, data_dir = tmp_workspace_dirs
    manual = vault_dir / "manual.md"
    manual.write_text("# Laptop Manual", encoding="utf-8")
    db_file = data_dir / "spatialos_memory.db"

    guard = PathGuard([vault_dir, data_dir])

    assert guard.validate_path(manual, must_exist=True) == manual.resolve()
    assert guard.validate_path("manual.md", must_exist=True) == manual.resolve()
    assert guard.validate_path(db_file, must_exist=False) == db_file.resolve()


@pytest.mark.parametrize(
    "bad_input",
    [
        "",
        "   ",
        "manual.md\x00.txt",
        r"\\server\share\secret.txt",
        "//server/share/secret.txt",
    ],
)
def test_path_guard_rejects_empty_null_and_unc(
    tmp_workspace_dirs: tuple[Path, Path], bad_input: str
) -> None:
    vault_dir, data_dir = tmp_workspace_dirs
    guard = PathGuard([vault_dir, data_dir])
    with pytest.raises(PathSecurityError):
        guard.validate_path(bad_input)


def test_path_guard_blocks_traversal_and_outside_paths(
    tmp_path: Path, tmp_workspace_dirs: tuple[Path, Path]
) -> None:
    vault_dir, data_dir = tmp_workspace_dirs
    env_file = tmp_path / ".env"
    env_file.write_text("SECRET=123", encoding="utf-8")

    guard = PathGuard([vault_dir, data_dir])

    for candidate in (
        "../.env",
        "../../secret.txt",
        vault_dir / ".." / ".env",
        env_file,
        Path(r"C:\Windows\System32\drivers\etc\hosts"),
        Path("/etc/passwd"),
    ):
        with pytest.raises(PathSecurityError):
            guard.validate_path(candidate)


def test_path_guard_must_exist_rejects_missing_file(
    tmp_workspace_dirs: tuple[Path, Path]
) -> None:
    vault_dir, data_dir = tmp_workspace_dirs
    guard = PathGuard([vault_dir, data_dir])
    with pytest.raises(PathSecurityError):
        guard.validate_path(vault_dir / "does_not_exist.txt", must_exist=True)


def test_path_guard_blocks_symlinks_and_ntfs_junctions(
    tmp_path: Path, tmp_workspace_dirs: tuple[Path, Path], monkeypatch: pytest.MonkeyPatch
) -> None:
    vault_dir, data_dir = tmp_workspace_dirs
    outside_dir = tmp_path / "outside"
    outside_dir.mkdir()
    outside_file = outside_dir / "secret.txt"
    outside_file.write_text("secret", encoding="utf-8")

    guard = PathGuard([vault_dir, data_dir])

    # 1. Real Windows NTFS junction (works without Administrator privilege)
    if os.name == "nt":
        junction_path = vault_dir / "junction_escape"
        proc = subprocess.run(
            ["cmd", "/c", "mklink", "/J", str(junction_path), str(outside_dir)],
            capture_output=True,
            text=True,
            check=False,
        )
        if proc.returncode == 0 and junction_path.exists():
            with pytest.raises(PathSecurityError):
                guard.validate_path(junction_path / "secret.txt")
            with pytest.raises(PathSecurityError):
                guard.validate_path(junction_path)

    # 2. Real symlink if OS permits unprivileged symlinks
    symlink_path = vault_dir / "sym_escape.txt"
    try:
        os.symlink(outside_file, symlink_path)
    except OSError:
        pass
    else:
        with pytest.raises(PathSecurityError):
            guard.validate_path(symlink_path)

    # 3. Explicit monkeypatch verification for symlink & junction detection inside root
    inside_file = vault_dir / "nested" / "doc.txt"
    inside_file.parent.mkdir(parents=True, exist_ok=True)
    inside_file.write_text("ok", encoding="utf-8")

    monkeypatch.setattr(Path, "is_symlink", lambda self: self == inside_file.parent)
    with pytest.raises(PathSecurityError):
        guard.validate_path(inside_file)

    monkeypatch.undo()
    if hasattr(os.path, "isjunction"):
        monkeypatch.setattr(os.path, "isjunction", lambda p: Path(p) == inside_file.parent)
        with pytest.raises(PathSecurityError):
            guard.validate_path(inside_file)


def test_network_guard_allows_public_http_and_https() -> None:
    guard = NetworkGuard(resolver=lambda host: ["93.184.216.34"])
    assert guard.validate_url("https://example.com/docs/ram") == "https://example.com/docs/ram"
    assert guard.validate_url("http://93.184.216.34/info") == "http://93.184.216.34/info"


@pytest.mark.parametrize(
    "blocked_url",
    [
        "",
        "   ",
        "file:///etc/passwd",
        "ftp://example.com/file.txt",
        "javascript:alert(1)",
        "https://user:pass@example.com/secret",
        "http://admin@example.com/",
        "http://localhost:8000/health",
        "https://api.localhost/v1",
        "http://printer.local/status",
        "http://metadata.internal/latest",
        "http://127.0.0.1:11434/api/tags",
        "http://[::1]:8000/",
        "http://169.254.169.254/latest/meta-data/",
        "http://[fe80::1]/",
        "http://10.0.0.1/admin",
        "http://172.16.5.4/internal",
        "http://192.168.1.1/router",
        "http://[fc00::1]/",
        "http://0.0.0.0:8000/",
        "http://[::]/",
        "http://224.0.0.1/",
        "http://[::ffff:127.0.0.1]/",
        "http://[::ffff:169.254.169.254]/latest/meta-data/",
        "http://[::ffff:10.0.0.1]/",
        "https://example.com/\nX-Header: bad",
    ],
)
def test_network_guard_blocks_ssrf_vectors(blocked_url: str) -> None:
    guard = NetworkGuard(resolver=lambda host: ["93.184.216.34"])
    with pytest.raises(NetworkSecurityError):
        guard.validate_url(blocked_url)


def test_network_guard_blocks_dns_resolving_to_private_or_loopback() -> None:
    rebind_guard = NetworkGuard(resolver=lambda host: ["93.184.216.34", "127.0.0.1"])
    with pytest.raises(NetworkSecurityError):
        rebind_guard.validate_url("https://rebind.example.com/")

    mapped_guard = NetworkGuard(resolver=lambda host: ["::ffff:169.254.169.254"])
    with pytest.raises(NetworkSecurityError):
        mapped_guard.validate_url("https://mapped.example.com/")


def test_action_policy_enforces_tool_allowlist_hops_and_query_bounds() -> None:
    policy = ActionPolicy(max_tool_hops=3, max_query_chars=100)

    for hop in (0, 1, 2):
        policy.validate_tool_call("rag_search", hop, "DDR4 SO-DIMM specs")
        policy.validate_tool_call("web_search", hop, "laptop ram guide")
        policy.validate_tool_call("memory_recall", hop, "ram type")

    with pytest.raises(PolicyViolationError):
        policy.validate_tool_call("web_search", 3, "exceeds max hops")

    with pytest.raises(PolicyViolationError):
        policy.validate_tool_call("web_search", -1, "negative hop")

    with pytest.raises(PolicyViolationError):
        policy.validate_tool_call("shell_exec", 0, "whoami")

    with pytest.raises(PolicyViolationError):
        policy.validate_tool_call("rag_search", 0, "   ")

    with pytest.raises(PolicyViolationError):
        policy.validate_tool_call("rag_search", 0, "x" * 101)


def test_network_guard_non_canonical_trailing_dot_and_alphanumeric_hosts() -> None:
    guard = NetworkGuard(resolver=lambda _host: ["93.184.216.34"])
    for blocked in ("http://127.1./", "http://0x7f000001./", "http://0177.1/"):
        with pytest.raises(NetworkSecurityError):
            guard.validate_url(blocked)

    assert guard.validate_url("https://0x1.example.com/docs") == "https://0x1.example.com/docs"
    assert guard.validate_url("https://v2.127.example.com/") == "https://v2.127.example.com/"
