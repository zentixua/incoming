#!/usr/bin/env python3
"""Daily check that the latest GitHub release is public on CurseForge (store-listing.yml).

A successful CurseForge upload only means the file entered moderation: a file held "Under Manual Review" is
invisible to players, and the upload step cannot see it. This reads the public file list the website uses
(no key) and keeps one open issue per missing version, closing it once the version is public.
"""
from datetime import datetime, timezone
import json
import subprocess
import sys
from urllib.request import Request, urlopen

PROJECT = 1770261
GRACE_HOURS = 48  # normal moderation takes minutes; past this the file is stuck or rejected
TITLE = "CurseForge: Incoming {version} is not public"
ISSUE_BODY = ("The upload succeeded but players do not see the file. Check its status in the authors console "
              "(https://authors.curseforge.com/#/projects/{project}/files); a file stuck in Under Manual Review "
              "needs a CurseForge support ticket (Authors support, Moderation, Files). This issue closes by itself "
              "once the version is public.")


def overdue(published_at, now, grace_hours=GRACE_HOURS):
    published = datetime.fromisoformat(published_at.replace("Z", "+00:00"))
    return (now - published).total_seconds() > grace_hours * 3600


def is_public(version, files):
    names = (f"Incoming {version}", f"incoming-{version}.jar")
    return any(f.get("status", 4) == 4 and (f.get("displayName") in names or f.get("fileName") in names)
               for f in files)


def curseforge_files():
    req = Request(f"https://www.curseforge.com/api/v1/mods/{PROJECT}/files?pageIndex=0&pageSize=50"
                  "&sort=dateCreated&sortDescending=true&removeAlphas=false",
                  headers={"User-Agent": "Mozilla/5.0 (Incoming store listing check)"})
    with urlopen(req, timeout=30) as response:
        return json.load(response)["data"]


def gh(*args):
    return subprocess.check_output(["gh", "api", *args], text=True)


def main():
    release = json.loads(gh("repos/{owner}/{repo}/releases/latest"))
    version = release["tag_name"].removeprefix("v")
    title = TITLE.format(version=version)
    open_issues = [i for i in json.loads(gh("repos/{owner}/{repo}/issues?state=open&per_page=100"))
                   if i["title"].startswith("CurseForge: Incoming ") and "pull_request" not in i]
    try:
        files = curseforge_files()
    except OSError as error:
        sys.exit(f"CurseForge public file list unavailable ({error}); nothing decided")
    public = is_public(version, files)
    for issue in open_issues:
        if public or issue["title"] != title:
            gh("-X", "PATCH", f"repos/{{owner}}/{{repo}}/issues/{issue['number']}", "-f", "state=closed")
            print(f"Closed #{issue['number']}: {issue['title']}")
    if public:
        print(f"CurseForge: Incoming {version} is public")
        return
    if not overdue(release["published_at"], datetime.now(timezone.utc)):
        print(f"CurseForge: Incoming {version} not public yet; within {GRACE_HOURS} h of the release")
        return
    if any(i["title"] == title for i in open_issues):
        print(f"CurseForge: Incoming {version} still not public; issue already open")
        return
    gh("repos/{owner}/{repo}/issues", "-f", f"title={title}",
       "-f", f"body={ISSUE_BODY.format(project=PROJECT)}")
    # The first missing day fails the run once (a notification); later days stay green with the issue open.
    sys.exit(f"Opened issue: {title}")


if __name__ == "__main__":
    main()
