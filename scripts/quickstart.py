"""Export the shaded HelloZero project directly from the quick start, using only Python 3."""

from pathlib import Path
import re
import xml.etree.ElementTree as ET
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
FILES = {
    "pom.xml",
    "src/main/resources/plugin.yml",
    "src/main/resources/messages/en.yml",
    "src/main/java/com/example/hellozero/HelloZero.java",
    "src/main/java/com/example/hellozero/HelloCommand.java",
}
BLOCK = re.compile(
    r"^<!-- hello-zero: (\S+) -->\n\n```(?:java|xml|yaml)\n(.+?\n)^```$",
    re.MULTILINE | re.DOTALL,
)


def main():
    guide = (ROOT / "docs/quickstart.md").read_text(encoding="utf-8")
    files = {}
    for name, content in BLOCK.findall(guide):
        if name not in FILES or name in files:
            raise SystemExit(f"Unexpected or repeated HelloZero file: {name}")
        files[name] = content
    if FILES - files.keys():
        raise SystemExit(f"Missing HelloZero blocks: {sorted(FILES - files.keys())}")

    ns = "{http://maven.apache.org/POM/4.0.0}"
    version = ET.parse(ROOT / "pom.xml").findtext(ns + "version")
    pom = ET.fromstring(files["pom.xml"])
    dependency = pom.find(f"{ns}dependencies/{ns}dependency[{ns}artifactId='UltiKits-Zero-Paper']")
    if dependency is None or dependency.findtext(ns + "version") != version:
        raise SystemExit(f"Update the quick start to use UltiKits-Zero-Paper {version}")

    files["src/main/resources/META-INF/LICENSE-UltiKits-Zero"] = (
        ROOT / "LICENSE"
    ).read_text(encoding="utf-8")
    output = ROOT / "target/hello-zero.zip"
    output.parent.mkdir(exist_ok=True)
    with ZipFile(output, "w") as archive:
        for name, content in sorted(files.items()):
            entry = ZipInfo("hello-zero/" + name)
            entry.external_attr = 0o100644 << 16
            archive.writestr(entry, content.encode("utf-8"), compress_type=ZIP_DEFLATED)
    print(f"Created {output} for Zero {version}")


if __name__ == "__main__":
    main()
