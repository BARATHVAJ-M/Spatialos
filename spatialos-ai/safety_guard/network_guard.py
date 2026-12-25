from __future__ import annotations

import ipaddress
import socket
from typing import Callable
from urllib.parse import urlsplit


class NetworkSecurityError(ValueError):
    """Raised when an outbound URL violates SSRF or scheme policies."""


def _default_dns_resolver(hostname: str) -> list[str]:
    try:
        infos = socket.getaddrinfo(hostname, None, type=socket.SOCK_STREAM)
    except OSError as exc:
        raise NetworkSecurityError(f"DNS resolution failed for '{hostname}': {exc}") from exc

    ips: list[str] = []
    for info in infos:
        sockaddr = info[4]
        if sockaddr:
            ip_str = str(sockaddr[0]).split("%", 1)[0]
            if ip_str not in ips:
                ips.append(ip_str)
    if not ips:
        raise NetworkSecurityError(f"DNS resolution returned no addresses for '{hostname}'.")
    return ips


class NetworkGuard:
    """Blocks SSRF vectors including localhost, private/link-local IPs, credentials, and IPv4-mapped IPv6."""

    _BLOCKED_SUFFIXES = (".localhost", ".local", ".internal")

    def __init__(self, resolver: Callable[[str], list[str]] | None = None) -> None:
        self._resolver = resolver or _default_dns_resolver

    def validate_url(self, url: str) -> str:
        if not isinstance(url, str) or not url.strip():
            raise NetworkSecurityError("URL must be a non-empty string.")
        if any(ch in url for ch in ("\x00", "\r", "\n", "\t")):
            raise NetworkSecurityError("URL contains forbidden control characters.")

        parsed = urlsplit(url.strip())
        scheme = (parsed.scheme or "").lower()
        if scheme not in {"http", "https"}:
            raise NetworkSecurityError(f"Unsupported URL scheme '{parsed.scheme}'; only http/https allowed.")

        if parsed.username is not None or parsed.password is not None or "@" in parsed.netloc:
            raise NetworkSecurityError("Embedded credentials in URL are not allowed.")

        host = parsed.hostname
        if not host:
            raise NetworkSecurityError("URL must contain a valid hostname.")
        if "%" in host:
            raise NetworkSecurityError("IPv6 zone identifiers are not allowed.")

        host_norm = host.rstrip(".").lower()
        if not host_norm:
            raise NetworkSecurityError("URL hostname cannot be empty.")

        if host_norm == "localhost" or any(host_norm.endswith(sfx) for sfx in self._BLOCKED_SUFFIXES):
            raise NetworkSecurityError(f"Local or internal hostname blocked: '{host_norm}'.")

        ip_obj = self._parse_ip_literal(host_norm)
        if ip_obj is None:
            resolved_ips = self._resolver(host_norm)
            if not resolved_ips:
                raise NetworkSecurityError(f"No IP addresses resolved for '{host_norm}'.")
            for ip_str in resolved_ips:
                clean_ip = ip_str.split("%", 1)[0]
                resolved_ip = self._parse_ip_literal(clean_ip)
                if resolved_ip is None:
                    raise NetworkSecurityError(f"Invalid resolved IP '{ip_str}' for '{host_norm}'.")
                self._validate_ip(resolved_ip, context=host_norm)
        else:
            self._validate_ip(ip_obj, context=host_norm)

        return url

    @staticmethod
    def _parse_ipv4_part(part: str) -> int | None:
        if not part:
            return None
        low = part.lower()
        if low.startswith("0x"):
            hex_digits = low[2:]
            if not hex_digits or not all(c in "0123456789abcdef" for c in hex_digits):
                return None
            return int(low, 16)
        if len(low) > 1 and low.startswith("0"):
            if not all("0" <= c <= "7" for c in low[1:]):
                return None
            return int(low, 8)
        if low.isdigit():
            return int(low, 10)
        return None

    @classmethod
    def _parse_ip_literal(
        cls,
        host_norm: str,
    ) -> ipaddress.IPv4Address | ipaddress.IPv6Address | None:
        try:
            return ipaddress.ip_address(host_norm)
        except ValueError:
            pass

        parts = host_norm.split(".")
        if not (1 <= len(parts) <= 4):
            return None

        nums: list[int] = []
        for part in parts:
            parsed_num = cls._parse_ipv4_part(part)
            if parsed_num is None or parsed_num < 0:
                return None
            nums.append(parsed_num)

        if len(nums) == 1:
            packed = nums[0]
            if packed > 0xFFFFFFFF:
                return None
        elif len(nums) == 2:
            if nums[0] > 0xFF or nums[1] > 0xFFFFFF:
                return None
            packed = (nums[0] << 24) | nums[1]
        elif len(nums) == 3:
            if nums[0] > 0xFF or nums[1] > 0xFF or nums[2] > 0xFFFF:
                return None
            packed = (nums[0] << 24) | (nums[1] << 16) | nums[2]
        else:
            if any(n > 0xFF for n in nums):
                return None
            packed = (nums[0] << 24) | (nums[1] << 16) | (nums[2] << 8) | nums[3]

        return ipaddress.IPv4Address(packed)

    @staticmethod
    def _validate_ip(ip_obj: ipaddress.IPv4Address | ipaddress.IPv6Address, context: str) -> None:
        if isinstance(ip_obj, ipaddress.IPv6Address) and ip_obj.ipv4_mapped is not None:
            ip_obj = ip_obj.ipv4_mapped

        if (
            ip_obj.is_private
            or ip_obj.is_loopback
            or ip_obj.is_link_local
            or ip_obj.is_multicast
            or ip_obj.is_reserved
            or ip_obj.is_unspecified
            or not ip_obj.is_global
        ):
            raise NetworkSecurityError(
                f"Blocked non-public IP address '{ip_obj}' for target '{context}'."
            )
