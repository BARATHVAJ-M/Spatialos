from __future__ import annotations

import base64
import binascii
from io import BytesIO

from PIL import Image, UnidentifiedImageError


class FrameValidationError(ValueError):
    """Raised when an incoming camera frame fails validation."""


_FORMAT_TO_MIME: dict[str, str] = {
    "JPEG": "image/jpeg",
    "MPO": "image/jpeg",
    "PNG": "image/png",
    "WEBP": "image/webp",
}


class FrameValidator:
    """Validates frame size, MIME type, base64/data-URI encoding, and image integrity."""

    def __init__(
        self,
        max_bytes: int = 5_242_880,
        allowed_mimes: tuple[str, ...] = ("image/jpeg", "image/png", "image/webp"),
        max_pixels: int = 25_000_000,
    ) -> None:
        if max_bytes <= 0:
            raise ValueError("max_bytes must be positive.")
        if max_pixels <= 0:
            raise ValueError("max_pixels must be positive.")
        self.max_bytes = int(max_bytes)
        self.allowed_mimes = tuple(m.lower() for m in allowed_mimes)
        self.max_pixels = int(max_pixels)

    def decode_input(
        self,
        raw_bytes: bytes | None = None,
        base64_or_data_uri: str | None = None,
        mime_type: str | None = None,
    ) -> bytes:
        effective_mime = mime_type.strip().lower() if mime_type else None

        if raw_bytes is not None and base64_or_data_uri is not None:
            raise FrameValidationError(
                "Provide either raw_bytes or base64_or_data_uri, not both."
            )

        if raw_bytes is not None:
            if not isinstance(raw_bytes, (bytes, bytearray)):
                raise FrameValidationError("raw_bytes must be bytes.")
            data = bytes(raw_bytes)
        elif base64_or_data_uri is not None:
            if not isinstance(base64_or_data_uri, str):
                raise FrameValidationError("base64_or_data_uri must be a string.")
            payload = base64_or_data_uri.strip()
            if not payload:
                raise FrameValidationError("Empty base64 frame input.")

            if payload.lower().startswith("data:"):
                header, sep, b64_part = payload.partition(",")
                if not sep:
                    raise FrameValidationError("Malformed data URI: missing comma separator.")
                meta = header[5:]
                if ";base64" not in meta.lower():
                    raise FrameValidationError("Data URI must use base64 encoding.")
                uri_mime = meta.split(";", 1)[0].strip().lower()
                if uri_mime:
                    if effective_mime is None:
                        effective_mime = uri_mime
                    elif effective_mime != uri_mime:
                        raise FrameValidationError(
                            f"MIME mismatch: '{effective_mime}' vs '{uri_mime}'."
                        )
                payload = b64_part.strip()

            # Fast pre-check before allocating large decoded buffer
            approx_bytes = (len(payload) * 3) // 4
            if approx_bytes > self.max_bytes + 4:
                raise FrameValidationError(
                    f"Encoded frame exceeds max_bytes limit ({self.max_bytes} bytes)."
                )

            try:
                data = base64.b64decode(payload, validate=True)
            except (binascii.Error, ValueError) as exc:
                raise FrameValidationError(f"Invalid base64 image payload: {exc}") from exc
        else:
            raise FrameValidationError("No image frame payload provided.")

        if effective_mime is not None and effective_mime not in self.allowed_mimes:
            raise FrameValidationError(f"Unsupported MIME type: '{effective_mime}'.")

        if not data:
            raise FrameValidationError("Image payload is empty.")
        if len(data) > self.max_bytes:
            raise FrameValidationError(
                f"Image payload size {len(data)} exceeds max_bytes ({self.max_bytes})."
            )

        self._verify_image_bytes(data, effective_mime)
        return data

    def _verify_image_bytes(self, data: bytes, declared_mime: str | None) -> None:
        try:
            with Image.open(BytesIO(data)) as img:
                width, height = img.size
                if width <= 0 or height <= 0:
                    raise FrameValidationError("Image has non-positive dimensions.")
                if width * height > self.max_pixels:
                    raise FrameValidationError(
                        f"Image pixel count {width * height} exceeds limit ({self.max_pixels})."
                    )

                img_format = (img.format or "").upper()
                detected_mime = _FORMAT_TO_MIME.get(img_format)
                if detected_mime is None or detected_mime not in self.allowed_mimes:
                    raise FrameValidationError(
                        f"Unsupported or unrecognized image format: '{img_format or 'unknown'}'."
                    )
                if declared_mime is not None and declared_mime != detected_mime:
                    raise FrameValidationError(
                        f"Declared MIME '{declared_mime}' does not match image format '{detected_mime}'."
                    )

                img.verify()
        except FrameValidationError:
            raise
        except Image.DecompressionBombError as exc:
            raise FrameValidationError(f"Image decompression bomb blocked: {exc}") from exc
        except (UnidentifiedImageError, OSError, SyntaxError, ValueError) as exc:
            raise FrameValidationError(f"Corrupted or invalid image bytes: {exc}") from exc
