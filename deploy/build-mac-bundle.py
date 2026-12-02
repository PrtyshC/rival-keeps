#!/usr/bin/env python3
"""Stream a Temurin macOS JRE tar.gz plus game files into one RivalKeeps bundle.

Runs on a Windows PC, so the JRE is never extracted: symlinks and exec bits
would be lost on NTFS. Each member is copied straight from the source archive
into the output archive, with the top-level folder renamed to RivalKeeps/runtime.

Usage: python -I build_mac_bundle.py <jre.tar.gz> <out.tar.gz> <project_dir> <jar_path>
"""
import io
import os
import sys
import tarfile

NEW_TOP = "RivalKeeps"
NEW_RUNTIME = NEW_TOP + "/runtime"
ASSET_DIRS = ["fonts", "sounds", "music", "third_party/tiny_swords"]

PLAY_SH = (
    "#!/bin/sh\n"
    "# Starts Rival Keeps with the Java that ships in this folder.\n"
    'cd "$(dirname "$0")" || exit 1\n'
    "# Files from the internet are quarantined; macOS then refuses the unsigned Java inside.\n"
    'xattr -dr com.apple.quarantine . 2>/dev/null\n'
    "# An Apple Silicon Java cannot run on an Intel chip. (The reverse works through Rosetta.)\n"
    'if file runtime/Contents/Home/bin/java | grep -q arm64 && [ "$(uname -m)" = x86_64 ] '
    '&& [ "$(sysctl -n hw.optional.arm64 2>/dev/null)" != 1 ]; then\n'
    '  echo "This download is for Apple Silicon Macs. Download the Intel version instead."\n'
    "  exit 1\n"
    "fi\n"
    "exec ./runtime/Contents/Home/bin/java -cp rival-keeps-1.0-all.jar "
    "com.rivalkeeps.client.ClientMain --host rivalkeeps.duckdns.org --port 5555\n"
)

PLAYERS_TXT = (
    "RIVAL KEEPS (Mac).\n"
    "1. Double-click the download to unpack it.\n"
    "2. Open Terminal (Cmd+Space, type Terminal).\n"
    '3. Type "sh " with a space after it, drag play.sh from the RivalKeeps folder into the window, press Return.\n'
    "4. Make an account (3 to 16 letters, numbers or _) with a throwaway password, then log in.\n"
    "5. Choose Random match, or Play vs AI.\n"
    'If macOS says the file is "damaged" or "cannot be opened", run this in Terminal, then try step 3 again: '
    "xattr -dr com.apple.quarantine <the RivalKeeps folder, dragged in>\n"
    "The download must match your Mac: Apple menu, About This Mac shows Apple M-series or Intel. "
    "Nothing to install; needs internet.\n"
)

ALLOWED_TYPES = {tarfile.DIRTYPE, tarfile.REGTYPE, tarfile.AREGTYPE,
                 tarfile.SYMTYPE, tarfile.LNKTYPE}


def check_name(name):
    if not name or name.startswith("/") or "\\" in name or ":" in name.split("/")[0]:
        raise SystemExit("refusing unsafe member name: %r" % name)
    if ".." in name.split("/"):
        raise SystemExit("refusing '..' in member name: %r" % name)


def rewrite_prefix(name, old, new):
    check_name(name)
    if name == old:
        return new
    if not name.startswith(old + "/"):
        raise SystemExit("member outside top folder %r: %r" % (old, name))
    return new + name[len(old):]


def clean_info(name, mode, typ, size=0, linkname="", mtime=0):
    ti = tarfile.TarInfo(name)
    ti.type = typ
    ti.mode = mode
    ti.size = size
    ti.linkname = linkname
    ti.mtime = mtime
    ti.uid = ti.gid = 0
    ti.uname = ti.gname = ""
    return ti


def add_dir(dst, arc_name):
    dst.addfile(clean_info(arc_name + "/", 0o755, tarfile.DIRTYPE))


def add_bytes(dst, arc_name, data, mode=0o644):
    ti = clean_info(arc_name, mode, tarfile.REGTYPE, size=len(data))
    dst.addfile(ti, io.BytesIO(data))


def add_file(dst, src_path, arc_name, mode=0o644):
    if os.path.islink(src_path) or not os.path.isfile(src_path):
        raise SystemExit("project input is not a plain file: %s" % src_path)
    ti = clean_info(arc_name, mode, tarfile.REGTYPE, size=os.path.getsize(src_path))
    with open(src_path, "rb") as f:
        dst.addfile(ti, f)


def add_tree(dst, src_root, arc_root):
    count = 0
    for dirpath, dirnames, filenames in os.walk(src_root):
        dirnames.sort()
        rel = os.path.relpath(dirpath, src_root).replace(os.sep, "/")
        arc_dir = arc_root if rel == "." else arc_root + "/" + rel
        add_dir(dst, arc_dir)
        for fname in sorted(filenames):
            add_file(dst, os.path.join(dirpath, fname), arc_dir + "/" + fname)
            count += 1
    return count


def copy_jre(src, dst):
    top = None
    copied = 0
    for member in src:
        name = member.name.rstrip("/")
        if top is None:
            top = name.split("/")[0]
        if member.type not in ALLOWED_TYPES:
            raise SystemExit("unsupported member type %r for %s" % (member.type, member.name))
        new_name = rewrite_prefix(name, top, NEW_RUNTIME)
        if member.isdir():
            ti = clean_info(new_name + "/", member.mode, tarfile.DIRTYPE, mtime=member.mtime)
            dst.addfile(ti)
        elif member.isreg():
            ti = clean_info(new_name, member.mode, tarfile.REGTYPE,
                            size=member.size, mtime=member.mtime)
            fobj = src.extractfile(member)
            dst.addfile(ti, fobj)
        elif member.issym():
            # Symlink targets are relative inside the JRE, so they stay as they are.
            ti = clean_info(new_name, member.mode, tarfile.SYMTYPE,
                            linkname=member.linkname, mtime=member.mtime)
            dst.addfile(ti)
        else:
            target = rewrite_prefix(member.linkname, top, NEW_RUNTIME)
            ti = clean_info(new_name, member.mode, tarfile.LNKTYPE,
                            linkname=target, mtime=member.mtime)
            dst.addfile(ti)
        copied += 1
    return top, copied


def main():
    if len(sys.argv) != 5:
        raise SystemExit(__doc__)
    jre_path, out_path, project, jar_path = sys.argv[1:5]

    if os.path.exists(out_path):
        os.remove(out_path)

    with tarfile.open(jre_path, "r:gz") as src, \
            tarfile.open(out_path, "w:gz", format=tarfile.PAX_FORMAT, compresslevel=9) as dst:
        add_dir(dst, NEW_TOP)
        add_dir(dst, NEW_TOP + "/assets")
        top, jre_count = copy_jre(src, dst)
        print("JRE top folder: %s, members copied: %d" % (top, jre_count))

        add_file(dst, jar_path, NEW_TOP + "/rival-keeps-1.0-all.jar")

        assets_root = os.path.join(project, "assets")
        add_file(dst, os.path.join(assets_root, "CREDITS.md"), NEW_TOP + "/assets/CREDITS.md")
        parents = set()
        for rel in ASSET_DIRS:
            parts = rel.split("/")
            for i in range(1, len(parts)):
                parents.add("/".join(parts[:i]))
        for parent in sorted(parents):
            add_dir(dst, NEW_TOP + "/assets/" + parent)
        for rel in ASSET_DIRS:
            n = add_tree(dst, os.path.join(assets_root, rel), NEW_TOP + "/assets/" + rel)
            print("assets/%s: %d files" % (rel, n))

        add_bytes(dst, NEW_TOP + "/play.sh", PLAY_SH.encode("utf-8"), mode=0o755)
        add_bytes(dst, NEW_TOP + "/PLAYERS.txt", PLAYERS_TXT.encode("utf-8"))

    print("wrote %s (%d bytes)" % (out_path, os.path.getsize(out_path)))


if __name__ == "__main__":
    main()
