from __future__ import annotations

import base64
from io import BytesIO

from PIL import Image, ImageOps

from camera_handler.frame_validator import FrameValidationError, FrameValidator
from schemas.perception_schemas import PreprocessedFrame


class FramePreprocessor:
    """Validates, EXIF-orients, downscales, and JPEG-encodes camera frames."""

    def __init__(
        self,
        max_px: int = 480,
        jpeg_quality: int = 82,
        validator: FrameValidator | None = None,
    ) -> None:
        if max_px <= 0:
            raise ValueError("max_px must be positive.")
        if not (1 <= jpeg_quality <= 100):
            raise ValueError("jpeg_quality must be between 1 and 100.")
        self.max_px = int(max_px)
        self.jpeg_quality = int(jpeg_quality)
        self.validator = validator if validator is not None else FrameValidator()

    def preprocess(
        self,
        raw_bytes: bytes | None = None,
        base64_or_data_uri: str | None = None,
        mime_type: str | None = None,
    ) -> PreprocessedFrame:
        validated_bytes = self.validator.decode_input(
            raw_bytes=raw_bytes,
            base64_or_data_uri=base64_or_data_uri,
            mime_type=mime_type,
        )

        try:
            with Image.open(BytesIO(validated_bytes)) as opened:
                oriented = ImageOps.exif_transpose(opened)
                if oriented is None:
                    oriented = opened

                if oriented.mode in ("RGBA", "LA") or (
                    oriented.mode == "P" and "transparency" in oriented.info
                ):
                    rgba = oriented.convert("RGBA")
                    rgb = Image.new("RGB", rgba.size, (0, 0, 0))
                    rgb.paste(rgba, mask=rgba.split()[3])
                elif oriented.mode != "RGB":
                    rgb = oriented.convert("RGB")
                else:
                    rgb = oriented.copy()

                w, h = rgb.size
                max_dim = max(w, h)
                if max_dim > self.max_px:
                    scale = self.max_px / float(max_dim)
                    new_w = max(1, min(self.max_px, int(round(w * scale))))
                    new_h = max(1, min(self.max_px, int(round(h * scale))))
                    rgb = rgb.resize((new_w, new_h), Image.Resampling.LANCZOS)

                out_w, out_h = rgb.size
                out_buf = BytesIO()
                rgb.save(out_buf, format="JPEG", quality=self.jpeg_quality, optimize=True)
                jpeg_bytes = out_buf.getvalue()
        except Image.DecompressionBombError as exc:
            raise FrameValidationError(f"Image decompression bomb blocked: {exc}") from exc
        except OSError as exc:
            raise FrameValidationError(f"Failed to decode or encode image: {exc}") from exc

        b64_str = base64.b64encode(jpeg_bytes).decode("ascii")
        return PreprocessedFrame(
            jpeg_bytes=jpeg_bytes,
            base64_str=b64_str,
            data_uri=f"data:image/jpeg;base64,{b64_str}",
            width=out_w,
            height=out_h,
            mime_type="image/jpeg",
        )
