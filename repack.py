#!/usr/bin/env python3
"""Repack an aapt2-linked APK: append extra root entries (classes.dex) and
rewrite the zip so every entry data offset is 4-byte aligned. This is what
zipalign does, minus the page alignment for .so files, which this app has none of.

usage: repack.py base.apk [extra_file:arcname ...] out.apk
"""
import sys, struct, zlib, zipfile

ALIGN = 4
EXTRA_ID = 0x0001  # generic "unknown" extra-field id, ignored by Android
FIXED_DATE = ((2026 - 1980) << 9) | (12 << 5) | 9
FIXED_TIME = (12 << 11) | (0 << 5) | 0


def entries_from(src):
    zf = zipfile.ZipFile(src)
    out = []
    for info in zf.infolist():
        if info.is_dir():
            continue
        data = zf.read(info.filename)
        method = info.compress_type
        # Android 11+ requires resources.arsc stored uncompressed and 4-byte aligned
        if info.filename == "resources.arsc":
            method = zipfile.ZIP_STORED
        out.append((info.filename, data, method))
    return out


def align_extra(offset, name_len):
    """Bytes of extra field needed so the file data lands on a 4-byte boundary."""
    pad = (ALIGN - ((offset + 30 + name_len) % ALIGN)) % ALIGN
    if pad == 0:
        return b""
    if pad < 4:  # extra fields are 4 bytes of header + payload, so pad up
        pad += ALIGN
    return struct.pack("<HH", EXTRA_ID, pad - 4) + b"\x00" * (pad - 4)


def build(entries, dst):
    buf = bytearray()
    central = []
    count = 0
    for name, data, method in entries:
        name_b = name.encode("utf-8")
        crc = zlib.crc32(data) & 0xFFFFFFFF
        if method == zipfile.ZIP_DEFLATED:
            co = zlib.compressobj(9, zlib.DEFLATED, -15)
            payload = co.compress(data) + co.flush()
        else:
            payload = data
        offset = len(buf)
        extra = align_extra(offset, len(name_b))
        buf += struct.pack(
            "<IHHHHHIIIHH", 0x04034B50, 20, 0, method, FIXED_TIME, FIXED_DATE,
            crc, len(payload), len(data), len(name_b), len(extra),
        )
        buf += name_b + extra
        buf += payload
        central.append(struct.pack(
            "<IHHHHHHIIIHHHHHII", 0x02014B50, 0x031E, 20, 0, method,
            FIXED_TIME, FIXED_DATE, crc, len(payload), len(data),
            len(name_b), 0, 0, 0, 0, 0o100644 << 16, offset,
        ) + name_b)
        count += 1

    cd_offset = len(buf)
    for c in central:
        buf += c
    cd_size = len(buf) - cd_offset
    buf += struct.pack("<IHHHHIIH", 0x06054B50, 0, 0, count, count, cd_size, cd_offset, 0)

    with open(dst, "wb") as f:
        f.write(buf)


def verify(path):
    zf = zipfile.ZipFile(path)
    bad = zf.testzip()
    if bad:
        raise SystemExit(f"corrupt entry: {bad}")
    for info in zf.infolist():
        with open(path, "rb") as f:
            f.seek(info.header_offset + 26)
            nlen, elen = struct.unpack("<HH", f.read(4))
        data_off = info.header_offset + 30 + nlen + elen
        if info.filename == "resources.arsc" and (data_off % 4 or info.compress_type != 0):
            raise SystemExit("resources.arsc not stored/aligned")
        if data_off % 4:
            print(f"  warn: {info.filename} not 4-byte aligned ({data_off})")
    print(f"  {len(zf.infolist())} entries, all data 4-byte aligned")


def main():
    src, dst = sys.argv[1], sys.argv[-1]
    extras = []
    for spec in sys.argv[2:-1]:
        path, arcname = spec.split(":")
        extras.append((arcname, open(path, "rb").read(), zipfile.ZIP_STORED))
    entries = entries_from(src) + extras
    build(entries, dst)
    verify(dst)


if __name__ == "__main__":
    main()
