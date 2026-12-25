"""Run with py -X utf8 tools/test_sync_shared.py in the 1.21.1 checkout."""
import json
from pathlib import Path
import unittest
from unittest.mock import patch

import sync_shared as sync
from shared_methods import merge_methods


class PortChecks(unittest.TestCase):
    def test_registries(self):
        sync.check_registries([])
        block = 'public static final DeferredBlock<Box> BOX = BLOCKS.register("box", Box::new);'
        item = 'public static final DeferredItem<BlockItem> BOX = ITEMS.registerSimpleBlockItem(YearEchoBlocks.BOX);'
        explicit = 'public static final RegistryObject<BlockItem> BOX = ITEMS.register("box", BoxItem::new);'
        blocks = sync.registry_ids(block, {})
        self.assertEqual(sync.registry_ids(item, blocks), sync.registry_ids(explicit, {}))
        with self.assertRaisesRegex(ValueError, "Missing"):
            sync.registry_ids(item, {})
        with self.assertRaisesRegex(ValueError, "duplicate"):
            sync.registry_ids(item + explicit.replace("BOX", "OTHER"), blocks)

        def load(root, path):
            raw = (sync.SOURCE / path).read_bytes()
            if root != sync.SOURCE and path.name == "YearEchoItems.java":
                return raw.replace(b'"firecracker_normal"', b'"renamed"')
            return raw

        with patch.object(sync, "load", side_effect=load), self.assertRaisesRegex(ValueError, "renamed"):
            sync.check_registries([Path("peer")])

    def test_method_plan(self):
        path = Path("src/A.java")
        old = b"class A {\n\tint work() { return 1; }\n\tint hook() { return 2; }\n}"
        new = old.replace(b"return 1", b"return 3")
        local = old.replace(b"return 2", b"return 4")
        target = Path("neo")
        for pair in (False, True):
            source = Path("forge") if pair else sync.SOURCE
            manifest = {"all": {}, "26.1.2": {}, "pair": {}}
            manifest["pair" if pair else "all"]["src/A.java"] = ["work"]
            files = {(sync.SOURCE, Path("tools/shared_methods.json")): json.dumps(manifest).encode(),
                     (source, path): new, (target, path): local}

            def plan():
                return sync.plan(target, "base", source=source, pair=pair)

            with self.subTest(pair=pair), patch.object(sync, "version", return_value="26.1.2"), \
                    patch.object(sync, "files", return_value=[]), patch.object(sync, "PAIR", ()), \
                    patch.object(sync, "load", side_effect=lambda root, name: files[root, name]), \
                    patch.object(sync.subprocess, "check_output", return_value=old) as show, \
                    patch.object(sync, "git", return_value=""):
                expected = local.replace(b"return 1", b"return 3")
                self.assertEqual(plan(), [(target / path, local, expected)])
                show.assert_called_once_with(["git", "-C", source, "show", "base:src/A.java"])
                files[target, path] = expected
                self.assertEqual(plan(), [])
                files[target, path] = local.replace(b"return 1", b"return 5")
                with self.assertRaisesRegex(ValueError, "diverged"):
                    plan()

    def test_languages(self):
        before = b'{"same": "old", "removed": "x"}'
        source = b'{"same": "new", "added": "y"}'
        target = b'{"same": "old", "removed": "x", "port": "z"}'
        update = sync.language_update(target, source, before)
        self.assertEqual(json.loads(update), {"same": "new", "added": "y", "port": "z"})
        self.assertEqual(sync.language_update(update, source, before), update)
        with self.assertRaises(ValueError):
            sync.language_update(b'{"same": "peer"}', source, before)

    def test_assets(self):
        for version in sync.PORTS:
            mappings = list(sync.files(version))
            self.assertEqual(len(mappings), len({dest for _, dest in mappings}))
            for origin, dest in mappings:
                self.assertEqual(origin.suffix, dest.suffix)
                self.assertFalse(dest.is_absolute() or ".." in dest.parts)
                self.assertTrue((sync.SOURCE / origin).is_file())
        sync.check_translations()

    def test_methods(self):
        source = b'class A {\n\tvoid work() {\n\t\tprint("}"); /* { */\n\t}\n\tint hook() { return 1; }\n}'
        current = source.replace(b'print("}")', b'old()').replace(b'return 1', b'return 2')
        change = lambda text, base: merge_methods("A.java", ["work"], text, source, base)
        result = change(current, current)
        self.assertEqual(result, source.replace(b'return 1', b'return 2'))
        self.assertEqual(change(result, current), result)
        with self.assertRaisesRegex(ValueError, "diverged"):
            change(current.replace(b"old()", b"peer()"), current)
        with self.assertRaisesRegex(ValueError, "overloaded"):
            change(current.replace(b"int hook()", b"int work(int n)"), current)
        with self.assertRaisesRegex(ValueError, "Missing"):
            change(current.replace(b"void work()", b"void other()"), current)

    def test_plan(self):
        source, target = sync.SOURCE, Path("peer")
        original, alias = Path("src/new.png"), Path("src/old.png")
        previous, incoming = b"\x80\r\nold", b"\x80\r\nnew"
        contents = {source: incoming, target: previous}
        with patch.object(sync, "version", return_value="1.20.1"), \
                patch.object(sync, "files", return_value=[(original, alias)]), \
                patch.object(sync, "load", side_effect=lambda root, path: b'{"all": {}, "1.20.1": {}}' if path.name == "shared_methods.json" else contents[root]), \
                patch.object(sync.subprocess, "check_output", return_value=previous), \
                patch.object(sync, "git", return_value="") as git:
            self.assertEqual(sync.plan(target, "base"), [(target / alias, previous, incoming)])
            git.return_value = " M src/old.png"
            with self.assertRaisesRegex(ValueError, "Uncommitted"):
                sync.plan(target, "base")
            contents[target] = b"local"
            with self.assertRaisesRegex(ValueError, "differs"):
                sync.plan(target, "base")
            contents[target] = incoming
            self.assertEqual(sync.plan(target, "base"), [])


if __name__ == "__main__":
    unittest.main()
