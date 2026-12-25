from __future__ import annotations

from pathlib import Path

from pypdf import PdfWriter

from config.settings_loader import SettingsLoader
from rag_system import MultimodalRAGPlugin, VaultDocumentLoader, VaultMediaIndexer
from safety_guard.path_guard import PathGuard
from schemas.plugin_contracts import RAGPlugin


def test_real_vault_fixtures_index_and_search() -> None:
    settings = SettingsLoader.load()
    vault_dir = settings.resolve_vault_dir()
    guard = PathGuard(allowed_roots=[vault_dir])

    doc_loader = VaultDocumentLoader(vault_dir=vault_dir, path_guard=guard)
    media_indexer = VaultMediaIndexer(vault_dir=vault_dir, path_guard=guard)
    rag = MultimodalRAGPlugin(doc_loader=doc_loader, media_indexer=media_indexer)
    assert isinstance(rag, RAGPlugin)

    total_count = rag.refresh_index()
    assert total_count >= 6

    result = rag.search("DDR5 SO-DIMM RAM slot laptop", top_k=4)
    assert len(result.chunks) >= 1
    sources = {chunk.source_path for chunk in result.chunks}
    assert "laptop_ram_guide.md" in sources or "sample_manual.pdf" in sources

    for chunk in result.chunks:
        assert chunk.untrusted is True
        assert chunk.tagged_text.startswith(f'[UNTRUSTED_VAULT_EXCERPT source="{chunk.source_path}"]\n')
        assert chunk.tagged_text.endswith("\n[/UNTRUSTED_VAULT_EXCERPT]")

    media_kinds = {m.kind for m in result.media}
    assert "image" in media_kinds
    assert "gif" in media_kinds
    assert "video" in media_kinds
    for media in result.media:
        assert media.url.startswith("/media/")

    # Verify .txt, .md, and .pdf vault documents are all parsed and searchable
    txt_result = rag.search("ESD precautions lithium-ion battery heatsink", top_k=6)
    txt_sources = {chunk.source_path for chunk in txt_result.chunks}
    assert "device_safety_manual.txt" in txt_sources

    all_doc_sources = {
        chunk["source_path"] for chunk in doc_loader.load_all()
    }
    assert {"laptop_ram_guide.md", "device_safety_manual.txt", "sample_manual.pdf"}.issubset(
        all_doc_sources
    )


def test_corrupt_pdf_encrypted_pdf_and_malformed_meta_json_are_isolated(tmp_path: Path) -> None:
    vault_dir = tmp_path / "vault"
    vault_dir.mkdir(parents=True, exist_ok=True)
    guard = PathGuard(allowed_roots=[vault_dir])

    # Valid markdown + valid image with malformed JSON sidecar
    (vault_dir / "good_notes.md").write_text(
        "# Cooling Fan Guide\nClean heatsink dust with compressed air.\n",
        encoding="utf-8",
    )
    (vault_dir / "fan.png").write_bytes(b"\x89PNG\r\n\x1a\n")
    (vault_dir / "fan.png.meta.json").write_text("{not valid json!!!", encoding="utf-8")

    # Corrupt PDF
    (vault_dir / "corrupt.pdf").write_bytes(b"%PDF-1.4\nGARBAGE_CORRUPT_CONTENT")

    # Encrypted PDF (created cleanly with pypdf)
    writer = PdfWriter()
    writer.add_blank_page(width=200, height=200)
    writer.encrypt("secret123")
    with (vault_dir / "encrypted.pdf").open("wb") as fh:
        writer.write(fh)

    doc_loader = VaultDocumentLoader(vault_dir=vault_dir, path_guard=guard)
    media_indexer = VaultMediaIndexer(vault_dir=vault_dir, path_guard=guard)
    rag = MultimodalRAGPlugin(doc_loader=doc_loader, media_indexer=media_indexer)

    count = rag.refresh_index()
    assert count == 2  # 1 valid md chunk + 1 valid png attachment

    res = rag.search("cooling fan heatsink", top_k=4)
    assert len(res.chunks) == 1
    assert res.chunks[0].source_path == "good_notes.md"
    assert len(res.media) == 1
    assert res.media[0].url == "/media/fan.png"
    assert res.media[0].caption == "Fan"


def test_real_vault_matches_plural_installations_with_video_and_gif() -> None:
    settings = SettingsLoader.load()
    vault_dir = settings.resolve_vault_dir()
    guard = PathGuard(allowed_roots=[vault_dir])
    rag = MultimodalRAGPlugin(
        doc_loader=VaultDocumentLoader(vault_dir=vault_dir, path_guard=guard),
        media_indexer=VaultMediaIndexer(vault_dir=vault_dir, path_guard=guard),
    )
    res = rag.search("explain the ram installations with video, gif", top_k=4)
    kinds = {m.kind for m in res.media}
    assert {"image", "gif", "video"}.issubset(kinds)


def test_sample_repair_clip_mp4_has_playable_video_frames() -> None:
    import av

    settings = SettingsLoader.load()
    mp4_path = settings.resolve_vault_dir() / "sample_repair_clip.mp4"
    assert mp4_path.exists()
    with av.open(str(mp4_path)) as container:
        video_streams = [s for s in container.streams if s.type == "video"]
        assert len(video_streams) >= 1
        frames = sum(1 for _ in container.decode(video=0))
        assert frames >= 30
