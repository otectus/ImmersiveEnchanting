"""Inspect the reobfuscated Forge artifact. Optionally compare the API with a previous JAR (JDK 17)."""
import json
import subprocess
import sys
import tomllib
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
props = dict(line.split("=", 1) for line in (root / "gradle.properties").read_text().splitlines()
             if "=" in line and not line.startswith("#"))
mod_id, name, version = (props[key] for key in ("mod_id", "mod_name", "mod_version"))
owner = props["mod_group"].replace(".", "/")
jar = root / "build" / "libs" / f"{props['mod_archive']}-{version}.jar"
legacy = "com/otectus/immersiveenchanting/"


def check(condition, message):
    if not condition:
        raise SystemExit(message)


def contracts(names):
    return sorted(entry for entry in names if entry.endswith(".class")
                  and (entry.startswith(legacy + "api/") or entry == legacy + "ritual/OutcomeBand.class"))


def signatures(path, names):
    classes = [name[:-6].replace("/", ".") for name in names]
    return subprocess.check_output(["javap", "-classpath", str(path), "-public", "-s", *classes])


check(list(jar.parent.glob("*.jar")) == [jar], "Expected a single release artifact")
with zipfile.ZipFile(jar) as archive:
    names = archive.namelist()
    check(len(set(names)) == len(names), "Duplicate archive path")
    check(not any(n.endswith(".jar") or "/smoketest/" in n or "/test/" in n for n in names), "Test or nested JAR")
    metadata = tomllib.loads(archive.read("META-INF/mods.toml").decode())
    mod, = metadata["mods"]
    check((mod["modId"], mod["displayName"], mod["version"]) == (mod_id, name, version), "Metadata mismatch")
    check(mod["logoFile"] in names and owner + "/ImmersiveEnchantment.class" in names, "Missing logo or entry")
    mixin_name = mod_id + ".mixins.json"
    check(mixin_name in archive.read("META-INF/MANIFEST.MF").decode(), "Missing mixin manifest")
    config = json.loads(archive.read(mixin_name))
    check(config["refmap"] in names, "Missing refmap")
    for mixin in config["mixins"] + config["client"]:
        check((config["package"] + "." + mixin).replace(".", "/") + ".class" in names, mixin)
    api = contracts(names)
    for n in names:
        if n.startswith(legacy) and n.endswith(".class"):
            check(n in api, f"Unexpected legacy type {n}")
        if n.endswith((".json", ".toml", ".mcmeta", ".MF")) or n.startswith("META-INF/services/"):
            contents = archive.read(n)
            check(b"${" not in contents and b"Immersive Enchanting" not in contents, n)
        if n.endswith(".json"):
            json.loads(archive.read(n))
    lang = [n for n in names if n.startswith(f"assets/{mod_id}/lang/") and n.endswith(".json")]
    en = json.loads(archive.read(f"assets/{mod_id}/lang/en_us.json"))
    for n in lang:
        check(json.loads(archive.read(n)).keys() == en.keys(), f"Translation keys differ in {n}")
    for prefix in ("assets", "data"):
        check(any(n.startswith(f"{prefix}/{mod_id}/") for n in names), prefix)
    print(f"{jar.name}: {name}, {mod_id}, {len(lang)} languages, {len(api)} public API class files")
if len(sys.argv) > 1:
    previous = Path(sys.argv[1])
    with zipfile.ZipFile(previous) as archive:
        old = contracts(archive.namelist())
    check(set(old).issubset(api), "Missing API class")
    check(signatures(previous, old) == signatures(jar, old), "Public signatures differ")
    print(f"Public descriptors match {previous.name}")
