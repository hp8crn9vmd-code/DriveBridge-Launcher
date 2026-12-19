"""Synthetic UI hierarchy checks, not device evidence."""
import unittest
import xml.etree.ElementTree as ET
from check_dock import PREFIX, RAIL, REGULAR, check


def fixture(keys):
    root = ET.Element("hierarchy")
    for index, key in enumerate(keys):
        ET.SubElement(root, "node", {
            "resource-id": PREFIX + key, "clickable": "true", "enabled": "true",
            "bounds": f"[0,{index*72}][90,{(index+1)*72}]",
        })
    return root


class DockTest(unittest.TestCase):
    def test_both_modes(self):
        check(fixture(RAIL), "receiver", 1.5)
        check(fixture(REGULAR), "regular", 1.5)

    def test_two_docks_and_duplicates(self):
        for keys in (RAIL + REGULAR, RAIL + RAIL, RAIL[:-1], tuple(reversed(RAIL))):
            with self.assertRaises(ValueError):
                check(fixture(keys), "receiver", 1)
        with self.assertRaises(ValueError):
            check(fixture(REGULAR + RAIL), "regular", 1)

    def test_inactive_or_clipped_controls(self):
        for attr, value in (("enabled", "false"), ("bounds", "[0,0][90,71]"),
                            ("bounds", "[0,0][90,73]"), ("bounds", "")):
            tree = fixture(RAIL)
            tree[0].set(attr, value)
            with self.assertRaises(ValueError):
                check(tree, "receiver", 1.5)
