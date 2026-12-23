"""Unit tests for TabPad Windows Setup & MIDI Connection Assistant."""
import ctypes
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

from windows.tabpad_assistant import (
    MIDIINCAPSW,
    format_short_midi,
    get_local_ip,
    list_midi_inputs,
    note_name,
    run_smoke_test,
)


class TabPadWindowsAssistantTests(unittest.TestCase):
    def test_midi_incapsw_struct_size(self) -> None:
        self.assertEqual(ctypes.sizeof(MIDIINCAPSW), 76)

    def test_note_naming(self) -> None:
        self.assertEqual(note_name(36), "C2")
        self.assertEqual(note_name(60), "C4")
        self.assertEqual(note_name(69), "A4")

    def test_decode_short_midi_messages(self) -> None:
        # Note On ch 10 (0x99), note 36 (0x24), vel 105 (0x69)
        msg = format_short_midi(0x99 | (36 << 8) | (105 << 16))
        self.assertIn("Pad/Key ON", msg)
        self.assertIn("C2", msg)
        self.assertIn("ch 10", msg)
        self.assertIn("vel 105", msg)

        # CC 74 value 64 on ch 1 (0xB0)
        cc = format_short_midi(0xB0 | (74 << 8) | (64 << 16))
        self.assertEqual(cc, "Control CC 74: value 64 · ch 1")

        # Clock tick ignored cleanly
        self.assertIsNone(format_short_midi(0xF8))

    def test_enumeration_and_smoke_gui(self) -> None:
        devs = list_midi_inputs()
        self.assertIsInstance(devs, list)
        ip = get_local_ip()
        self.assertTrue(len(ip) >= 7)
        self.assertEqual(run_smoke_test(), 0)


if __name__ == "__main__":
    unittest.main(verbosity=2)
