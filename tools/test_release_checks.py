"""Regression checks for release gates and publishing, using local fake APIs only."""
import hashlib
from http.server import BaseHTTPRequestHandler, HTTPServer
import importlib.util
import io
import itertools
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import threading
import unittest
from unittest.mock import patch
import zipfile

import clean_install
import prepare_publish
import release_checks

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("curseforge_check", ROOT / ".github/scripts/curseforge_check.py")
curseforge = importlib.util.module_from_spec(spec)
spec.loader.exec_module(curseforge)


class BuildFixture:
    """GitHub responses for a release and the CI run that created it."""

    def __init__(self, jar=b"checked jar"):
        self.jar = jar
        self.sha = "a" * 40
        self.release = {"author": {"login": "github-actions[bot]"}, "target_commitish": self.sha,
                        "published_at": "2026-10-26T04:35:34Z"}
        self.asset = {"name": "incoming-1.2.3.jar", "uploader": {"login": "github-actions[bot]"},
                      "created_at": "2026-10-26T04:35:32Z"}
        self.runs = [{"id": 42, "head_sha": self.sha, "event": "workflow_dispatch", "head_branch": "main",
                      "path": ".github/workflows/release.yml", "status": "completed", "conclusion": "success"}]
        self.jobs = [{"name": name, "head_sha": self.sha, "status": "completed", "conclusion": "success",
                      "started_at": "2026-10-26T04:35:23Z", "completed_at": "2026-10-26T04:35:36Z"}
                     for name in ("Релиз",)]
        archive = io.BytesIO()
        with zipfile.ZipFile(archive, "w") as zipped:
            zipped.writestr(self.asset["name"], jar)
        self.archive = archive.getvalue()
        self.artifacts = [{"id": 99, "name": "incoming-jar", "expired": False,
                           "digest": "sha256:" + hashlib.sha256(self.archive).hexdigest(),
                           "workflow_run": {"head_sha": self.sha, "id": 42}}]

    @staticmethod
    def key(path):
        return "jobs" if "/jobs?" in path else "artifacts" if "/artifacts?" in path else "workflow_runs"

    def items(self, path):
        return {"workflow_runs": self.runs, "jobs": self.jobs, "artifacts": self.artifacts}[self.key(path)]

    def verify(self, sha256=None):
        with patch.object(prepare_publish, "api_pages", side_effect=lambda path, key: self.items(path)), \
                patch("subprocess.check_output", return_value=self.archive):
            return prepare_publish.verify_build(self.release, self.asset, self.sha,
                                                sha256 or hashlib.sha256(self.jar).hexdigest())


class OpenContentsTests(unittest.TestCase):
    """The jar says what it holds (META-INF/CONTENTS.txt); a library, a call or an archive it does not tell of is found, nested too."""

    @staticmethod
    def jar(files):
        out = io.BytesIO()
        with zipfile.ZipFile(out, "w") as zipped:
            for name, data in files.items():
                zipped.writestr(name, data)
        return out.getvalue()

    @staticmethod
    def compiled(*texts, strings=(), methods=()):
        """A class file as far as the checks read it: its texts, its strings, and a call of each method."""
        pool, count = b"", 0

        def add(raw):
            nonlocal pool, count
            pool, count = pool + raw, count + 1
            return count

        def text(value):
            return add(b"\x01" + len(value).to_bytes(2) + value.encode())

        for value in texts:
            text(value)
        for value in strings:
            add(b"\x08" + text(value).to_bytes(2))
        refs = {}
        for owner, name in methods:
            if (owner, name) not in refs:
                of = add(b"\x07" + text(owner).to_bytes(2))
                named = add(b"\x0c" + text(name).to_bytes(2) + text("()V").to_bytes(2))
                refs[owner, name] = add(b"\x0a" + of.to_bytes(2) + named.to_bytes(2))
        code = b"".join(b"\xb6" + refs[method].to_bytes(2) for method in methods)
        return b"\xca\xfe\xba\xbe\0\0\0\x41" + (count + 1).to_bytes(2) + pool + code

    OPENS = ("java/lang/reflect/Field", "setAccessible")

    def check(self, files, whole=True):
        """A jar whose every told class does what the text says of it, with the files changed (None: taken away)."""
        does = {"writes files": ("java/nio/file/Files", "write"), "loads native code": ("java/lang/System", "load"),
                "asks Java for a property": ("java/lang/System", "getProperty"), "names an address": ("java/net/URI", "create"),
                "finds classes by name": ("java/lang/Class", "forName"),
                "asks whether a key is down": ("com/mojang/blaze3d/platform/InputConstants", "isKeyDown"),
                "stands in the network pipeline": ("io/netty/channel/ChannelPipeline", "addFirst"),
                "asks Java's management interface": ("java/lang/management/ManagementFactory", "getThreadMXBean")}
        classes, names = {}, {name for _, told in release_checks.ONLY.values() for name in told}
        for name in names:
            calls = [does[what] for what, (_, told) in release_checks.ONLY.items() if name in told and what in does]
            private = release_checks.PRIVATE_OF_MODS.get(name, ())
            classes[name + ".class"] = self.compiled(*private, methods=calls + [self.OPENS] * len(private))
        told = " ".join(name.rpartition("/")[2].partition("$")[0] for name in names) + " " + " ".join(sum(release_checks.PRIVATE_OF_MODS.values(), ()))
        mine, library = {"META-INF/CONTENTS.txt": told} if whole else {}, {}
        for name, data in {**(classes if whole else {}), **files}.items():
            (mine if name.startswith(release_checks.MOD) else library)[name] = data
        mine["META-INF/jarjar/library.jar"] = self.jar({n: d for n, d in library.items() if d is not None})
        with zipfile.ZipFile(io.BytesIO(self.jar({n: d for n, d in mine.items() if d is not None}))) as opened:
            release_checks.open_contents(opened)

    def test_a_jar_as_told_passes(self):
        library = b"native"
        self.check({"META-INF/jolt/linux64/libjoltjni.so": library, "META-INF/jolt/classes/B.class": library,
                    "META-INF/jolt/SHA256SUMS.txt": "# originals\n" + "0" * 64 + "  a.jar\n# here\n"
                                                    + "".join(f"{hashlib.sha256(library).hexdigest()}  {file}\n"
                                                              for file in ("linux64/libjoltjni.so", "classes/B.class")),
                    "ua/zentix/D.class": self.compiled("os.name", methods=[("java/nio/file/Files", "newInputStream")])})

    def test_a_mod_over_the_libraries_need_not_do_all(self):
        self.check({"ua/zentix/destruction/jolt/Solids.class": self.compiled(methods=[("java/lang/System", "load")])}, whole=False)
        with self.assertRaisesRegex(ValueError, "in the jar only"):
            self.check({"ua/zentix/A.class": self.compiled(methods=[("java/lang/System", "load")])}, whole=False)

    def test_what_the_text_denies_is_found(self):
        for method in (("java/net/Socket", "connect"), ("java/net/URLEncoder", "encode"), ("java/net/URL", "openStream"), ("java/net/HttpURLConnection", "connect"),
                       ("java/lang/ProcessBuilder", "start"), ("java/lang/Runtime", "addShutdownHook"), ("java/lang/System", "getenv"),
                       ("java/lang/StackWalker", "walk"), ("java/lang/Thread", "getStackTrace"), ("java/lang/Exception", "getStackTrace"), ("net/minecraft/Util$OS", "openUri"),
                       ("net/minecraft/network/Connection", "connectToServer"), ("oshi/SystemInfo", "getHardware"), ("java/lang/Boolean", "getBoolean"),
                       ("java/lang/Integer", "getInteger"), ("org/lwjgl/glfw/GLFW", "glfwGetKey"), ("java/lang/invoke/MethodHandles$Lookup", "defineClass")):
            with self.subTest(method=method), self.assertRaisesRegex(ValueError, "says the mod does not do it"):
                self.check({"ua/zentix/A.class": self.compiled(methods=[method])})

    def test_a_text_is_looked_at_too(self):
        with self.assertRaisesRegex(ValueError, "/proc/stat"):
            self.check({"ua/zentix/A.class": self.compiled(strings=["/proc/stat"])})
        with self.assertRaisesRegex(ValueError, "more than the name of the system"):
            self.check({"ua/zentix/destruction/run/Physics.class": self.compiled(strings=["os.name", "user.home"], methods=[("java/lang/System", "getProperty")])})

    def test_a_new_place_and_a_gone_one_are_found(self):
        for method in (("java/nio/file/Files", "writeString"), ("net/minecraft/nbt/NbtIo", "writeCompressed"), ("java/lang/Class", "forName"), ("java/lang/System", "getProperty"),
                       ("java/net/InetSocketAddress", "getPort")):
            with self.subTest(method=method), self.assertRaisesRegex(ValueError, "in the jar only .'ua/zentix/A'"):
                self.check({"ua/zentix/A.class": self.compiled(methods=[method])})
        with self.assertRaisesRegex(ValueError, "in the text only .'ua/zentix/incoming/legacy/OldNamespace'"):
            self.check({"ua/zentix/incoming/legacy/OldNamespace.class": None})

    def test_private_members_are_counted(self):
        name = "ua/zentix/scene/view/VoxyDepth.class"
        for data in (self.compiled("pipeline", methods=[self.OPENS] * 2), self.compiled("other", methods=[self.OPENS])):
            with self.subTest(data=data), self.assertRaisesRegex(ValueError, "private members opened"):
                self.check({name: data})
        with self.assertRaisesRegex(ValueError, "private members opened"):
            self.check({"ua/zentix/A.class": self.compiled(methods=[("java/lang/reflect/Field", "trySetAccessible")])})

    def test_an_untold_file_is_found(self):
        for name, data in (("a/lib.so", b""), ("a/data.zip", b""), ("a/other.bin", b""), ("inner.jar", b""), ("com/other/Thing.class", self.compiled()),
                           ("ua/zentix/lab/Film.class", self.compiled()), ("META-INF/jolt/SHA256SUMS.txt", "0" * 64 + "  linux64/x.so\n")):
            with self.subTest(name=name), self.assertRaises(ValueError):
                self.check({**({"META-INF/jolt/linux64/x.so": b"x"} if "SHA256" in name else {}), name: data})


class CommitTests(unittest.TestCase):
    def test_a_release_jar_names_the_released_commit(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "incoming.jar"
            with zipfile.ZipFile(path, "w") as jar:
                jar.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nSource-Commit: " + "a" * 40 + "\r\n")
            release_checks.check_commit(path, "a" * 40)
            with self.assertRaises(ValueError):
                release_checks.check_commit(path, "b" * 40)


class BuildProvenanceTests(unittest.TestCase):
    def test_checked_jar_from_successful_release_dispatch_is_accepted(self):
        self.assertEqual(42, BuildFixture().verify())

    def test_manual_release_and_clobbered_asset_are_rejected(self):
        for owner in ("release", "asset"):
            with self.subTest(owner=owner):
                fixture = BuildFixture()
                (fixture.release["author"] if owner == "release" else fixture.asset["uploader"])["login"] = "maintainer"
                with self.assertRaisesRegex(ValueError, "GitHub Actions release job"):
                    fixture.verify()

    def test_swapped_jar_is_rejected_even_with_bot_uploader_and_matching_release_digest(self):
        with self.assertRaisesRegex(ValueError, "differs from the successful CI build artifact"):
            BuildFixture().verify(hashlib.sha256(b"unchecked local jar").hexdigest())

    def test_moved_tag_is_rejected_even_if_new_commit_has_a_successful_build(self):
        fixture = BuildFixture()
        fixture.release["target_commitish"] = "b" * 40
        with self.assertRaisesRegex(ValueError, "tag moved"):
            fixture.verify()

    def test_run_and_job_must_be_successful_and_for_the_tag_commit(self):
        for part, field, value in itertools.product(("run", "release"), ("status", "conclusion", "head_sha"),
                                                    ("failure", "cancelled", "skipped", "in_progress", "b" * 40)):
            with self.subTest(part=part, field=field, value=value):
                fixture = BuildFixture()
                target = {"run": fixture.runs[0], "release": fixture.jobs[0]}[part]
                target[field] = value
                with self.assertRaisesRegex(ValueError, "No successful release build"):
                    fixture.verify()

    def test_other_workflows_events_branches_and_missing_jobs_are_rejected(self):
        for field, value in (("event", "pull_request"), ("path", ".github/workflows/other.yml"),
                             ("head_branch", "unreviewed-branch")):
            with self.subTest(field=field):
                fixture = BuildFixture()
                fixture.runs[0][field] = value
                with self.assertRaisesRegex(ValueError, "No successful release build"):
                    fixture.verify()
        fixture = BuildFixture()
        fixture.jobs.clear()
        with self.assertRaisesRegex(ValueError, "No successful release build"):
            fixture.verify()

    def test_bot_release_or_asset_created_outside_the_release_job_is_rejected(self):
        for part, field in (("release", "published_at"), ("asset", "created_at")):
            fixture = BuildFixture()
            getattr(fixture, part)[field] = "2026-10-26T05:00:00Z"
            with self.assertRaisesRegex(ValueError, "No successful release build"):
                fixture.verify()

    def test_missing_expired_wrong_run_and_corrupt_artifacts_fail_closed(self):
        for case in ("missing", "duplicate", "expired", "sha", "run", "archive"):
            with self.subTest(case=case):
                fixture = BuildFixture()
                if case == "missing":
                    fixture.artifacts.clear()
                elif case == "duplicate":
                    fixture.artifacts *= 2
                elif case == "expired":
                    fixture.artifacts[0]["expired"] = True
                elif case in ("sha", "run"):
                    fixture.artifacts[0]["workflow_run"]["head_sha" if case == "sha" else "id"] = "other"
                else:
                    fixture.archive = b"corrupt archive"
                with self.assertRaises(ValueError):
                    fixture.verify()

    def test_paginated_github_responses_are_not_truncated(self):
        with patch.object(prepare_publish, "gh", return_value='[{"jobs":[1]},{"jobs":[2]}]') as api:
            self.assertEqual([1, 2], prepare_publish.api_pages("actions/runs/42/jobs?per_page=100", "jobs"))
            self.assertEqual(("api", "--paginate", "--slurp"), api.call_args.args[:3])


class ReleaseTests(unittest.TestCase):
    def test_partial_store_configuration_fails_before_any_upload(self):
        for token, project, key in itertools.product(("", "set"), repeat=3):
            env = {"MODRINTH_TOKEN": "test", "CURSEFORGE_TOKEN": token,
                   "CURSEFORGE_ID": "123" if project else "", "CURSEFORGE_API_KEY": key}
            with self.subTest(token=bool(token), project=bool(project), key=bool(key)):
                self.assertEqual((True, False), release_checks.store_config("draft", env))
                for step in ("submit", "release"):
                    if project and not (token and key):
                        with self.assertRaises(ValueError):
                            release_checks.store_config(step, env)
                    else:
                        self.assertEqual((True, bool(project)), release_checks.store_config(step, env))
        with self.assertRaises(ValueError):
            release_checks.store_config("release", {})
        with self.assertRaises(ValueError):
            release_checks.store_config("draft", {"CURSEFORGE_TOKEN": "x", "CURSEFORGE_ID": "1", "CURSEFORGE_API_KEY": "x"})

    def test_unapproved_curseforge_does_not_block_modrinth_and_warns_in_summary(self):
        with tempfile.TemporaryDirectory() as temp:
            summary = Path(temp) / "summary"
            env = os.environ | {"MODRINTH_TOKEN": "test", "CURSEFORGE_TOKEN": "test",
                                "CURSEFORGE_ID": "", "CURSEFORGE_API_KEY": "", "GITHUB_STEP_SUMMARY": str(summary)}
            for step in ("draft", "submit", "release"):
                result = subprocess.run(["python3", str(ROOT / "tools/release_checks.py"), "stores", step],
                                        env=env, capture_output=True, text=True)
                self.assertEqual(0, result.returncode, result.stderr)
                self.assertIn("Modrinth: configured", result.stdout)
                if step == "draft":
                    self.assertIn("CurseForge is skipped in draft mode", result.stdout)
                    self.assertNotIn("::warning::", result.stdout)
                else:
                    self.assertIn("::warning::CurseForge is disabled", result.stdout)
            self.assertEqual(2, summary.read_text().count("**Warning:** CurseForge is disabled"))

    def test_semver_rejects_empty_or_leading_zero_identifiers(self):
        for version in ("3.8.1", "1.0.0-rc.1", "0.0.1+build.001"):
            self.assertTrue(release_checks.valid_version(version), version)
        for version in ("3.8", "03.8.1", "1.0.0-01", "1.0.0-rc..1", "1.0.0+"):
            self.assertFalse(release_checks.valid_version(version), version)

    def test_test_build_version_is_never_released(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "mod").mkdir()
            for version in ("3.14.1-rc.1", "3.15.0-dev"):
                (root / "mod/gradle.properties").write_text(f"mod_version={version}\n")
                with self.assertRaisesRegex(ValueError, "test build"):
                    release_checks.release_preflight(root)

    def test_local_client_is_rejected_before_touching_files(self):
        with patch.dict(os.environ, {"GITHUB_ACTIONS": "false", "CLAUDE_CODE_REMOTE": "false"}):
            with self.assertRaisesRegex(ValueError, "only in the cloud"):
                clean_install.smoke(Path("does-not-exist.jar"), client=True)

    def test_changelog_and_jar_come_from_selected_tag(self):
        with tempfile.TemporaryDirectory() as temp:
            destination = Path(temp) / "dist"
            contents = io.BytesIO()
            with zipfile.ZipFile(contents, "w") as jar:
                jar.writestr("META-INF/neoforge.mods.toml", '[[mods]]\nmodId="incoming"\nversion="1.2.3"\n')
            digest = "sha256:" + hashlib.sha256(contents.getvalue()).hexdigest()
            ci = BuildFixture(contents.getvalue())
            calls = []

            def output(args, **kwargs):
                calls.append(args)
                if args[0] == "gh" and "/actions/" in args[-1]:
                    if args[-1].endswith("/zip"):
                        return ci.archive
                    return json.dumps([{ci.key(args[-1]): ci.items(args[-1])}])
                if args[:2] == ["gh", "api"]:
                    release = ci.release | {"draft": False, "assets": [ci.asset | {"digest": digest}]}
                    return json.dumps(release)
                if args[:2] == ["git", "rev-parse"]:
                    return "a" * 40
                if args[-1].endswith("gradle.properties"):
                    return "mod_version=1.2.3\n"
                if args[-1].endswith("1.2.3.md"):
                    return b"Notes from tag\n"
                if args[-1].endswith("modrinth.json"):
                    return '{"client_side":"required", "server_side":"required"}'
                self.fail(f"Unexpected command: {args}")

            def run(args, **kwargs):
                if args[:3] == ["gh", "release", "download"]:
                    (destination / "incoming-1.2.3.jar").write_bytes(contents.getvalue())

            env = {"GITHUB_OUTPUT": str(Path(temp) / "output"), "GITHUB_STEP_SUMMARY": str(Path(temp) / "summary"),
                   "GITHUB_SHA": "b" * 40}
            with patch.dict(os.environ, env), patch("subprocess.check_output", side_effect=output), patch("subprocess.run", side_effect=run):
                prepare_publish.prepare("1.2.3", destination)
                self.assertEqual(b"Notes from tag\n", (destination / "changelog.md").read_bytes())
                self.assertIn(["git", "show", "a" * 40 + ":docs/releases/1.2.3.md"], calls)
                self.assertIn("successful build run `42`", (Path(temp) / "summary").read_text())
                digest = "sha256:" + "0" * 64
                with self.assertRaisesRegex(ValueError, "SHA256"):
                    prepare_publish.prepare("1.2.3", destination)

    def test_curseforge_pagination_duplicate_and_conflict(self):
        with tempfile.TemporaryDirectory() as temp:
            jar = Path(temp) / "incoming-1.2.3.jar"
            jar.write_bytes(b"jar")
            file = {"id": 42, "fileName": jar.name, "fileStatus": 10,
                    "hashes": [{"algo": 1, "value": hashlib.sha1(b"jar").hexdigest()}]}
            def request(path):
                index = int(re.search(r"index=(\d+)", path)[1])
                return {"data": [{"fileName": "older.jar", "hashes": []}] if index == 0 else [file],
                        "pagination": {"resultCount": 1, "totalCount": 2}}
            self.assertEqual(42, curseforge.find_file("1", jar, request))
            file["fileStatus"] = 3
            with self.assertRaisesRegex(ValueError, "moderation"):
                curseforge.find_file("1", jar, request)
            file["hashes"] = []
            with self.assertRaisesRegex(ValueError, "different contents"):
                curseforge.find_file("1", jar, request)

    def test_curseforge_receipt_prevents_repeat_while_file_is_not_public(self):
        with tempfile.TemporaryDirectory() as temp:
            jar = Path(temp) / "incoming-1.2.3.jar"
            jar.write_bytes(b"jar")
            deployments, states, creates = [], {}, []

            def api(path, data=None):
                if path.startswith("deployments?"):
                    return deployments
                if path == "deployments":
                    creates.append(data)
                    deployment = {"id": len(creates), "payload": data["payload"]}
                    deployments.insert(0, deployment)
                    return deployment
                deployment_id = int(path.split("/")[1])
                if data is None:
                    return [{"state": states[deployment_id]}]
                self.assertIs(False, data["auto_inactive"])
                states[deployment_id] = data["state"]
                return {}

            self.assertEqual((True, 1), curseforge.reserve_upload("123", jar, "1.2.3", api))
            with self.assertRaisesRegex(ValueError, "verify its outcome"):
                curseforge.reserve_upload("123", jar, "1.2.3", api)
            self.assertEqual(1, len(creates))
            with patch.dict(os.environ, {"GITHUB_REPOSITORY": "example/mod", "GITHUB_RUN_ID": "1"}):
                curseforge.record_upload("1", "success", api)
            self.assertEqual((False, None), curseforge.reserve_upload("123", jar, "1.2.3", api))
            self.assertEqual(1, len(creates))
            states[1] = "failure"
            with self.assertRaisesRegex(ValueError, "verify its outcome"):
                curseforge.reserve_upload("123", jar, "1.2.3", api)
            states[1] = "inactive"
            self.assertEqual((True, 2), curseforge.reserve_upload("123", jar, "1.2.3", api))
            jar.write_bytes(b"different jar")
            with self.assertRaisesRegex(ValueError, "different jar"):
                curseforge.reserve_upload("123", jar, "1.2.3", api)
            self.assertEqual(2, len(creates))


class ModrinthTests(unittest.TestCase):
    def run_page(self, missing=False, new=False):
        requests = []
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            jar = root / "test.jar"
            jar.write_bytes(b"jar")
            image = root / "present.png"
            image.write_bytes(b"image")
            store = {"slug": "test", "gallery": [{"file": str(image)}]}
            if missing:
                store["gallery"].append({"file": str(root / "missing.png")})
            (root / "store.json").write_text(json.dumps(store))
            (root / "body.md").write_text("Page body")
            project = {"id": "test-id", "status": "draft", "gallery": [{"url": "https://cdn.example/old.png"}]}

            class Handler(BaseHTTPRequestHandler):
                def log_message(self, *args):
                    pass

                def handle_request(self):
                    requests.append((self.command, self.path))
                    self.rfile.read(int(self.headers.get("Content-Length", 0)))
                    code, body = 204, {}
                    if self.command == "GET":
                        code, body = (404, {}) if new or self.path.startswith("/version_file/") else (200, project)
                    elif self.command == "POST" and self.path == "/project":
                        code, body = 200, project
                    self.send_response(code)
                    self.end_headers()
                    self.wfile.write(json.dumps(body).encode())

                do_GET = do_POST = do_PATCH = do_DELETE = handle_request

            with HTTPServer(("127.0.0.1", 0), Handler) as server:
                thread = threading.Thread(target=server.serve_forever, daemon=True)
                thread.start()
                env = os.environ | {"MODRINTH_TOKEN": "test", "MODRINTH_API": f"http://127.0.0.1:{server.server_port}",
                                    "STORE_JSON": str(root / "store.json"), "BODY_MD": str(root / "body.md"),
                                    "BODY_RU_MD": "",
                                    "GITHUB_OUTPUT": str(root / "output"), "GITHUB_STEP_SUMMARY": str(root / "summary")}
                try:
                    result = subprocess.run(["bash", str(ROOT / ".github/scripts/modrinth.sh"), "page", "draft", str(jar)],
                                            env=env, cwd=root, capture_output=True, text=True, timeout=20)
                finally:
                    server.shutdown()
                    thread.join()
            return result, requests, (root / "output").read_text() if (root / "output").exists() else ""

    def test_missing_media_causes_no_remote_mutations(self):
        result, requests, _ = self.run_page(missing=True)
        self.assertNotEqual(0, result.returncode)
        self.assertIn("required media file is missing", result.stdout)
        self.assertEqual([("GET", "/project/test")], requests)

    def test_new_draft_can_upload_first_version(self):
        result, _, output = self.run_page(new=True)
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("id=test-id", output)
        self.assertIn("upload=true", output)




if __name__ == "__main__":
    unittest.main()
