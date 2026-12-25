"""Check shared YearEcho sources. Supply --apply-from REV to update clean peers."""
import argparse
from collections import Counter
import json
import re
import subprocess
from pathlib import Path

from shared_methods import merge_methods

SOURCE = Path(__file__).resolve().parents[1]
JAVA = Path("src/main/java/top/ctnstudio/yearecho")
SHARED = (
    JAVA / "client/firework/RocketChairControls.java",
    JAVA / "world/entity/firework/RocketChairEngine.java",
    JAVA / "client/render/granular/DustpanContacts.java",
    JAVA / "common/gameplay/placement/PlacementAssist.java",
    JAVA / "events/client/OperationHints.java",
    JAVA / "client/decoration/PyroVisuals.java",
    JAVA / "registry/YearEchoBlockTags.java",
    JAVA / "registry/YearEchoEntityTypeTags.java",
    JAVA / "registry/YearEchoItemTags.java",
    JAVA / "api/firework/FireworkProgram.java",
    JAVA / "client/granular/GrainOptions.java",
    JAVA / "common/decoration/Ink.java",
    JAVA / "common/gameplay/firecracker/fuse/FuseState.java",
    JAVA / "util/client/creative/CreativeTabBannerUtil.java",
    JAVA / "client/render/granular/GrainLayout.java",
    JAVA / "client/render/granular/GrainDetail.java",
    JAVA / "network/clientbound/BlastProfile.java",
    JAVA / "client/render/trajectory/TrajectoryMesh.java",
    JAVA / "client/firework/WorkbenchParameters.java",
    JAVA / "client/decoration/InkBrush.java",
    JAVA / "world/block/decoration/PaperLayout.java",
    JAVA / "registry/CreativeCatalog.java",
    JAVA / "network/serverbound/ServerActions.java",
    JAVA / "world/entity/festival/NianGroundCombat.java",
    JAVA / "world/entity/firework/ChairLanding.java",
    JAVA / "world/entity/firework/BasinCapture.java",
    JAVA / "world/entity/firecracker/BasinImpact.java",
    JAVA / "world/blockentity/firecracker/WirePropagation.java",
    JAVA / "server/firecracker/BurstEjection.java",
    JAVA / "world/entity/firecracker/BigRedBurn.java",
    JAVA / "common/gameplay/placement/PlacementSearch.java",
    JAVA / "world/entity/physics/PropContacts.java",
    JAVA / "client/compat/jei/WorldWaxingCategory.java",
    JAVA / "client/compat/jei/WorldWaxingRecipe.java",
    JAVA / "client/effect/CrossfadeLoopSound.java",
    JAVA / "mixin/client/RocketChairTurnMixin.java",
    JAVA / "mixin/entity/ServerPlayerTeleportSequenceAccessor.java",
    JAVA / "util/TimeUnits.java",
    JAVA / "util/client/particle/HandParticlePositionUtil.java",
    JAVA / "util/collision/PropPoseUtil.java",
    JAVA / "util/entity/BasinHeadLandingUtil.java",
    JAVA / "util/entity/TntBasinContact.java",
    JAVA / "util/firecracker/FirecrackerTrajectoryUtil.java",
    JAVA / "util/firecracker/FireworkFlightUtil.java",
    JAVA / "api/physics/BlastField.java",
    JAVA / "api/physics/IPhysicsBody.java",
    JAVA / "api/physics/PhysicsMaterial.java",
    JAVA / "common/collision/OrientedBox.java",
    JAVA / "server/physics/BasinContacts.java",
    JAVA / "server/physics/BasinProgress.java",
    JAVA / "server/physics/BlastPhysics.java",
    JAVA / "server/physics/EntityMotion.java",
    JAVA / "server/physics/GrainToolContacts.java",
    JAVA / "server/physics/PropIslands.java",
    JAVA / "server/physics/PropTicks.java",
    JAVA / "util/collision/ContactManifold.java",
    JAVA / "util/collision/EntityContactBoxes.java",
    JAVA / "util/collision/EntityMovementContacts.java",
    JAVA / "world/entity/firecracker/BigRedContacts.java",
    JAVA / "world/entity/firecracker/BigRedPhysics.java",
    JAVA / "world/entity/firework/ChainBodyPhysics.java",
    JAVA / "world/entity/firework/ChainSwing.java",
    JAVA / "world/entity/physics/BodyMass.java",
    JAVA / "world/entity/physics/EntityGlueAnchor.java",
    JAVA / "world/entity/physics/FreeMotion.java",
    JAVA / "world/entity/physics/ISegmentedBody.java",
    JAVA / "world/entity/physics/PropRestState.java",
    JAVA / "world/entity/physics/PropRopeSolver.java",
    JAVA / "world/entity/physics/PropSleep.java",
    JAVA / "world/entity/physics/SegmentContacts.java",
    JAVA / "world/entity/physics/StickyContact.java",
    JAVA / "api/firecracker/IChainIgnitable.java",
    JAVA / "api/tick/StackTicker.java",
    JAVA / "common/gameplay/firecracker/fuse/FuseTiming.java",
    JAVA / "common/gameplay/firecracker/fuse/WireBurnTiming.java",
    JAVA / "server/firecracker/BlastDamage.java",
    JAVA / "server/firecracker/ChainIgnition.java",
    JAVA / "server/firecracker/FirecrackerScheduler.java",
    JAVA / "server/firecracker/FuseDeadlines.java",
    JAVA / "util/server/firecracker/FuseStackUtil.java",
    Path("src/verification/java/top/ctnstudio/yearecho/world/entity/physics/PhysicsChecks.java"),
    Path("src/verification/java/top/ctnstudio/yearecho/server/firecracker/PyroChecks.java"),
    Path("src/verification/java/top/ctnstudio/yearecho/server/firecracker/SimulationChecks.java"),
    Path("src/verification/java/top/ctnstudio/yearecho/client/render/granular/GrainSimulationChecks.java"),
    Path("src/verification/java/top/ctnstudio/yearecho/server/firecracker/RocketChairChecks.java"),
)
LANG = Path("src/generated/resources/assets/yearecho/lang")
ASSETS = Path("src/main/resources/assets/yearecho")
PORTS = ("1.20.1", "26.1.2")
PROVIDERS = {"zh_cn": "ZhCn", "en_us": "EnUs"}
PAIR = (
    "client/creative/CreativeSidebar.java", "util/collision/BasinRayBounds.java",
    "world/entity/projectile/firecracker/BowProjectile.java", "server/physics/SnapCrackerTicks.java",
    "common/gameplay/firecracker/fuse/FuseMode.java", "common/firework/ShowRocketFlight.java",
)


def git(root, *args):
    return subprocess.check_output(["git", "-C", root, *args]).decode("utf-8").replace("\r\n", "\n")


def data(raw, path):
    return raw if path.suffix in {".png", ".ogg"} else raw.replace(b"\r\n", b"\n")


def load(root, path):
    dest = root / path
    if not dest.is_relative_to(root) or dest.resolve() != dest or not dest.is_file():
        raise ValueError(f"Missing, linked or external file: {dest}")
    return dest.read_bytes()


def provider(name):
    return JAVA / "data/client/lang" / (name + "LanguageProvider.java")


def check_translations():
    reference = None
    for locale, name in PROVIDERS.items():
        entries = json.loads(load(SOURCE, LANG / (locale + ".json")))
        java = load(SOURCE, provider(name)).decode()
        values = re.findall(r'^\s*add\(.*?, (".*")\);', java, re.M)
        direct = re.findall(r'^\s*add\(("[^"]+"), (".*")\);', java, re.M)
        if (Counter(map(json.loads, values)) != Counter(entries.values())
                or any(entries.get(json.loads(k)) != json.loads(v) for k, v in direct)):
            raise ValueError(f"Regenerate {locale} after editing {provider(name)}")
        slots = {key: sorted(re.findall(r"%(?:\d+\$)?[sdf]", value)) for key, value in entries.items()}
        if reference is not None and slots != reference:
            raise ValueError("Different translation keys or placeholders between locales")
        reference = slots


REGISTRIES = ("Blocks", "Items", "EntityTypes", "BlockEntityTypes", "Sounds", "RecipeSerializers")
FIELD = re.compile(r"public static final (?:RegistryObject|DeferredItem|DeferredBlock|DeferredHolder|Supplier)"
                   r"<[^;=]+?>\s+(\w+)\s*=\s*([^;]+);")


def registry_ids(text, blocks):
    entries = {}
    for field, expression in FIELD.findall(text):
        literal = re.search(r'"([a-z0-9_./-]+)"', expression)
        block = re.search(r"YearEchoBlocks\.(\w+)", expression)
        name = literal[1] if literal else blocks.get(block[1]) if block else None
        if not name or field in entries or name in entries.values():
            raise ValueError(f"Missing or duplicate registration: {field} ({name})")
        entries[field] = name
    if not entries:
        raise ValueError("No public registry entries found")
    return entries


def check_registries(targets):
    folder = JAVA / "registry"
    expected = {}
    for root in [SOURCE, *targets]:
        tables = {}
        for kind in REGISTRIES:
            path = folder / f"YearEcho{kind}.java"
            entries = registry_ids(load(root, path).decode(), tables.get("Blocks", {}))
            tables[kind] = entries
            reference = expected.setdefault(kind, entries)
            if entries != reference:
                diff = sorted(entries.items() ^ reference.items())
                raise ValueError(f"Registry mismatch in {root / path}: {diff}")
        catalog = load(root, folder / "CreativeCatalog.java").decode()
        missing = tables["Items"].keys() ^ set(re.findall(r"YearEchoItems\.(\w+)", catalog))
        if missing:
            raise ValueError(f"Creative catalog mismatch in {root}: {sorted(missing)}")


def files(version):
    for path in SHARED:
        yield path, path
    for locale, name in PROVIDERS.items():
        path = LANG / (locale + ".json")
        yield path, path
        if version == "26.1.2":
            yield provider(name), provider(name)
    path = JAVA / ("util/ModStreamCodecs.java" if version == "26.1.2" else "mixin/item/BucketEquipmentMixin.java")
    yield path, path
    mapping = json.loads(load(SOURCE, Path("tools/shared_assets.json")))
    for source, targets in mapping.items():
        yield ASSETS / source, ASSETS / targets[PORTS.index(version)]


def language_update(current, incoming, previous):
    target, source = json.loads(current), json.loads(incoming)
    if previous is None:
        if all(target.get(k) == v for k, v in source.items()):
            return current
        return incoming
    old = json.loads(previous)
    for key in old.keys() | source.keys():
        if target.get(key) == source.get(key):
            continue
        if target.get(key) != old.get(key):
            raise ValueError(f"Translation conflict: {key}")
        if key in source:
            target[key] = source[key]
        else:
            target.pop(key, None)
    text = json.dumps(target, ensure_ascii=False, indent=2, sort_keys=True)
    return (text + ("\n" if current.endswith(b"\n") else "")).encode()


def version(root):
    match = re.search(r"(?m)^minecraft_version=(.+)$", (root / "gradle.properties").read_text("utf-8"))
    if not match or match[1] not in PORTS or root == SOURCE:
        raise ValueError(f"Unexpected target: {root}")
    return match[1]


def checked_changes(root, changes):
    names = [p.relative_to(root).as_posix() for p, _, _ in changes]
    if len(set(names)) != len(names):
        raise ValueError(f"Duplicate destinations: {root}")
    for offset in range(0, len(names), 80):
        batch = names[offset:offset + 80]
        if git(root, "status", "--porcelain", "--", *batch):
            raise ValueError(f"Uncommitted changes in target files: {root}")
        git(root, "ls-files", "--error-unmatch", "--", *batch)


def plan(target, base, *, source=SOURCE, pair=False):
    port = version(target)
    paths = [(JAVA / k, JAVA / k) for k in PAIR] if pair else list(files(port))
    manifest = json.loads(load(SOURCE, Path("tools/shared_methods.json")))
    selected = {}
    for group in (("pair",) if pair else ("all", port)):
        for name, members in manifest[group].items():
            path = Path(name)
            if path.suffix != ".java" or not path.is_relative_to("src"):
                raise ValueError(f"Unexpected method file: {path}")
            selected.setdefault(path, []).extend(members)
    if set(selected).intersection(dest for _, dest in paths):
        raise ValueError("Cannot mix whole-file and method sync")
    changes = []
    for origin, path in [*paths, *((path, path) for path in selected)]:
        if path in selected and len(set(selected[path])) != len(selected[path]):
            raise ValueError(f"Duplicate sync entry: {path}")
        raw = load(target, path)
        current = data(raw, path)
        incoming = data(load(source, origin), origin)
        if path in selected:
            updated = merge_methods(path, selected[path], current, incoming, None, report=not base)
            if updated == current:
                continue
        elif current == incoming:
            continue
        previous = None
        if base:
            blob = subprocess.check_output(["git", "-C", source, "show", f"{base}:{origin.as_posix()}"])
            previous = data(blob, origin)
        if path in selected:
            if base:
                updated = merge_methods(path, selected[path], current, incoming, previous)
        elif path.parent == LANG:
            updated = language_update(current, incoming, previous)
        else:
            if base and current != previous:
                raise ValueError(f"Target differs from shared base: {target / path}")
            updated = incoming
        if updated == current:
            continue
        print(f"{target.name}: {path}")
        if path.suffix == ".json":
            json.loads(updated)
        if path.suffix not in {".png", ".ogg"} and b"\r\n" in raw:
            updated = updated.replace(b"\n", b"\r\n")
        changes.append((target / path, raw, updated))
    if base:
        checked_changes(target, changes)
    return changes


def revision(root, ref):
    return git(root, "rev-parse", "--verify", "--end-of-options", ref + "^{commit}").strip()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("targets", type=Path, nargs="+")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--apply-from", metavar="REV", help="last shared revision in 1.21.1")
    mode.add_argument("--pair-from", metavar="REV", help="only port the two-peer files from 1.20.1 to 26.1.2")
    args = parser.parse_args()
    targets = list(dict.fromkeys(path.resolve() for path in args.targets))
    peers = {version(p): p for p in targets}
    if len(peers) != len(targets):
        raise ValueError("Only one target per Minecraft version is allowed")
    if not (args.apply_from or args.pair_from):
        check_registries(targets)
    changes = []
    if not args.pair_from:
        check_translations()
        base = revision(SOURCE, args.apply_from) if args.apply_from else None
        changes = [change for target in targets for change in plan(target, base)]
    if args.pair_from and len(peers) != 2:
        raise ValueError("Pair sync requires both 1.20.1 and 26.1.2")
    if len(peers) == 2 and not args.apply_from:
        forge, neo = (peers[k] for k in PORTS)
        previous = revision(forge, args.pair_from) if args.pair_from else None
        changes.extend(plan(neo, previous, source=forge, pair=True))
    if not changes:
        print("Shared sources, assets and translations match.")
        return 0
    if not (args.apply_from or args.pair_from):
        print(f"{len(changes)} differences. No files written.")
        return 1
    for path, old, new in changes:
        if path.read_bytes() != old:
            raise ValueError(f"File changed during sync: {path}")
    for path, old, new in changes:
        path.write_bytes(new)
    print(f"Updated {len(changes)} files. Review and test each branch before committing.")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(str(error)) from error
