"""Fail when a version in rune-bom/pom.xml differs from the same version in the root pom.xml.

The root pom keeps its own copy of the versions rune-bom publishes (see the comment in rune-bom/pom.xml),
so nothing else notices when a bump, for example a CVE fix, reaches only one of them.
"""
import sys
import xml.etree.ElementTree as ET

NS = "{http://maven.apache.org/POM/4.0.0}"

# rune-bom property -> root pom property, where the names differ.
ROOT_NAME = {"slf4j-api.version": "slf4j.version", "mockito.version": "mockito-core.version"}
# rune-bom properties the root pom has no version for, because it takes them from a BOM it imports.
NOT_IN_ROOT = {"hamcrest.version"}


def properties(pom_path):
    root = ET.parse(pom_path).getroot()
    props = root.find(NS + "properties")
    return {p.tag.removeprefix(NS): (p.text or "").strip() for p in props}


def mismatches(bom_path, root_path):
    bom, root = properties(bom_path), properties(root_path)
    problems = []
    for name, version in sorted(bom.items()):
        if name in NOT_IN_ROOT:
            continue
        root_name = ROOT_NAME.get(name, name)
        if root_name not in root:
            problems.append(f"{name} is in rune-bom but {root_name} is not in the root pom")
        elif root[root_name] != version:
            problems.append(f"{name} is {version} in rune-bom but {root_name} is {root[root_name]} in the root pom")
    return problems


if __name__ == "__main__":
    found = mismatches("rune-bom/pom.xml", "pom.xml")
    for problem in found:
        print("::error::" + problem)
    sys.exit(1 if found else 0)
