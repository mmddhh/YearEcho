"""Check shared YearEcho sources. Supply --apply-from REV to update clean peers."""
import argparse
import json
import re
import subprocess
from pathlib import Path

SOURCE = Path(__file__).resolve().parents[1]
JAVA = Path("src/main/java/top/ctnstudio/yearecho")
SHARED = (
    JAVA / "client/firework/RocketChairControls.java",
    JAVA / "world/entity/firework/RocketChairEngine.java",
    JAVA / "client/render/granular/DustpanContacts.java",
    JAVA / "common/gameplay/placement/PlacementAssist.java",
    JAVA / "events/client/OperationHints.java",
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
    Path("src/verification/java/top/ctnstudio/yearecho/server/firecracker/RocketChairChecks.java"),
)
LANG = Path("src/generated/resources/assets/yearecho/lang")
PREFIX = "tooltip.yearecho.controls."


def git(root, *args):
    return subprocess.check_output(["git", "-C", root, *args]).decode("utf-8").replace("\r\n", "\n")


def files(version):
    yield from SHARED
    for locale, provider in (("zh_cn", "ZhCn"), ("en_us", "EnUs")):
        yield LANG / (locale + ".json")
        if version != "1.20.1":
            yield JAVA / "data/client/lang" / (provider + "LanguageProvider.java")


def section(path, text):
    if path in SHARED:
        return text
    # Preserve the other translations, their ordering and formatting.
    if path.suffix == ".json":
        json.loads(text)
    lines = text.splitlines(keepends=True)
    selected = [line for line in lines if '"' + PREFIX in line]
    part = "".join(selected)
    keys = [line.split('"', 2)[1] for line in selected]
    if not selected or text.count(part) != 1 or len(keys) != len(set(keys)):
        raise ValueError(f"Expected one contiguous controls section in {path}")
    return part


def check_translations():
    reference = None
    for locale, provider in (("zh_cn", "ZhCn"), ("en_us", "EnUs")):
        data = json.loads((SOURCE / LANG / (locale + ".json")).read_text("utf-8"))
        path = JAVA / "data/client/lang" / (provider + "LanguageProvider.java")
        entries = section(path, (SOURCE / path).read_text("utf-8"))
        declared = dict(json.loads("[" + pair + "]") for pair in re.findall(r"add\((.*)\);", entries))
        generated = {key: value for key, value in data.items() if key.startswith(PREFIX)}
        if declared != generated:
            raise ValueError(f"Regenerate {locale} after editing {path}")
        slots = {key: sorted(re.findall(r"%(?:\d+\$)?s", text)) for key, text in generated.items()}
        if reference is not None and slots != reference:
            raise ValueError("Different translation keys or placeholders between locales")
        reference = slots


def plan(target, base):
    version = re.search(r"(?m)^minecraft_version=(.+)$", (target / "gradle.properties").read_text("utf-8"))
    if not version or version[1] not in {"1.20.1", "26.1.2"} or target == SOURCE:
        raise ValueError(f"Unexpected target: {target}")
    paths = list(files(version[1]))
    changes = []
    for path in paths:
        dest = target / path
        if dest.resolve() != dest or not dest.is_file():
            raise ValueError(f"Missing or linked file: {dest}")
        incoming = section(path, (SOURCE / path).read_text("utf-8"))
        raw = dest.read_bytes()
        text = raw.decode("utf-8").replace("\r\n", "\n")
        current = section(path, text)
        if current == incoming:
            continue
        print(f"{target.name}: {path}")
        if base:
            previous = git(SOURCE, "show", f"{base}:{path.as_posix()}")
            if current != section(path, previous):
                raise ValueError(f"Target differs from shared base: {dest}")
        updated = text.replace(current, incoming, 1) if path not in SHARED else incoming
        if path.suffix == ".json":
            json.loads(updated)
        if b"\r\n" in raw:
            updated = updated.replace("\n", "\r\n")
        changes.append((dest, raw, updated.encode("utf-8")))
    if base and changes:
        names = [p.relative_to(target).as_posix() for p, _, _ in changes]
        if git(target, "status", "--porcelain", "--", *names):
            raise ValueError(f"Uncommitted changes in target files: {target}")
        git(target, "ls-files", "--error-unmatch", "--", *names)
    return changes


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("targets", type=Path, nargs="+")
    parser.add_argument("--apply-from", metavar="REV", help="last shared commit in the source branch")
    args = parser.parse_args()
    check_translations()
    base = None
    if args.apply_from:
        base = git(SOURCE, "rev-parse", "--verify", "--end-of-options", args.apply_from + "^{commit}").strip()
    targets = list(dict.fromkeys(path.resolve() for path in args.targets))
    changes = [change for target in targets for change in plan(target, base)]
    if not changes:
        print("Shared sources and controls match.")
        return 0
    if not base:
        print(f"{len(changes)} differences. No files written.")
        return 1
    for path, old, new in changes:
        if path.read_bytes() != old:
            raise ValueError(f"File changed during sync: {path}")
        path.write_bytes(new)
    print(f"Updated {len(changes)} files. Review and test each branch before committing.")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        raise SystemExit(str(error)) from error
