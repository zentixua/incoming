"""Offline checks for the daily CurseForge listing check's decisions."""
from datetime import datetime, timezone
import unittest

import store_listing


class StoreListingTest(unittest.TestCase):
    def test_version_found_by_display_or_file_name(self):
        self.assertTrue(store_listing.is_public("3.15.2", [{"displayName": "Incoming 3.15.2"}]))
        self.assertTrue(store_listing.is_public("3.15.2", [{"fileName": "incoming-3.15.2.jar"}]))
        self.assertFalse(store_listing.is_public("3.15.2", [{"displayName": "Incoming 3.14.2",
                                                             "fileName": "incoming-3.14.2.jar"}]))

    def test_grace_period(self):
        now = datetime(2026, 12, 21, 12, 0, tzinfo=timezone.utc)
        self.assertFalse(store_listing.overdue("2026-12-20T12:00:00Z", now))
        self.assertTrue(store_listing.overdue("2026-12-13T03:00:00Z", now))


if __name__ == "__main__":
    unittest.main()
