import glob
import os
import shutil
import subprocess
import sys
import tempfile
import urllib.request

REPO = "https://packages.termux.dev/apt/termux-main"
PREFIX = "data/data/com.termux/files/usr"
SKIP = {"termux-exec", "termux-tools", "termux-keyring", "termux-licenses"}


def index():
    url = f"{REPO}/dists/stable/main/binary-aarch64/Packages"
    text = urllib.request.urlopen(url).read().decode()
    packages = {}
    for stanza in text.split("\n\n"):
        fields = {}
        for line in stanza.splitlines():
            if ": " in line and not line.startswith(" "):
                key, value = line.split(": ", 1)
                fields[key] = value
        if "Package" in fields:
            packages[fields["Package"]] = fields
    return packages


def depends(fields):
    out = []
    for item in fields.get("Depends", "").split(","):
        name = item.split("|")[0].split("(")[0].strip()
        if name:
            out.append(name)
    return out


def resolve(packages):
    seen, queue = [], ["proot"]
    while queue:
        name = queue.pop(0)
        if name in seen or name in SKIP or name not in packages:
            continue
        seen.append(name)
        queue.extend(depends(packages[name]))
    return seen


def main():
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "proot")
    shutil.rmtree(out, ignore_errors=True)
    os.makedirs(out)

    packages = index()
    chosen = resolve(packages)
    print("proot packages:", " ".join(chosen))

    work = tempfile.mkdtemp()
    for name in chosen:
        deb = os.path.join(work, name + ".deb")
        urllib.request.urlretrieve(f"{REPO}/{packages[name]['Filename']}", deb)
        dest = os.path.join(work, name)
        os.makedirs(dest)
        subprocess.check_call(["ar", "x", deb], cwd=dest)
        subprocess.check_call(["tar", "-xf", "data.tar.xz"], cwd=dest)

        root = os.path.join(dest, PREFIX)
        for lib in glob.glob(os.path.join(root, "lib", "*.so*")):
            shutil.copy(os.path.realpath(lib), os.path.join(out, os.path.basename(lib)))

        if name == "proot":
            shutil.copy(os.path.join(root, "bin", "proot"), os.path.join(out, "proot"))
            shutil.copy(os.path.join(root, "libexec", "proot", "loader"), os.path.join(out, "proot-loader"))

    shutil.rmtree(work)
    print("assets:", " ".join(sorted(os.listdir(out))))


if __name__ == "__main__":
    sys.exit(main())
