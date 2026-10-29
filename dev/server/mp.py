#!/usr/bin/env python3
"""Harvest Sweep on a real dedicated server with a client that sends only what a vanilla client sends, over a
jittery link (M1 vanilla-client spike, PRD 4 pillar 3).

mp.py [--mc 26.3] [--port 25681] [--jitter-ms 80]

The server runs the mod; the client connects through a TCP proxy that delays every chunk by a random 0-jitter ms
(order kept) and cuts it into pieces, so packets arrive split across ticks. The client (Scenarios.multiplayer,
mode mp-vanilla) clicks the way a player's client does (Minecraft.startUseItem on the crosshair target): empty hand
with a block / bread in the offhand, a netherite hoe with an ender pearl / shield in the offhand. It checks that the crop
is picked and replanted, its own arm swings, and the offhand follow-up (block placed, bread eaten, pearl thrown,
shield raised) never happens. The mod jar is loaded on the client only for the test driver; the mod's client side is
an empty stub, so the wire behaviour equals a vanilla client (a jar-less client has no driver to click with).
Work dir: dev/server/.work/mp-<mc>. Pattern from mods/HotAirBalloons/dev/server/mp.py.
"""
import argparse
import asyncio
import importlib.util
import random
import re
import shutil
import subprocess
import sys
import threading
import time
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
WS = ROOT.parents[1]
sys.path.insert(0, str(WS / "tools/ModTest"))
sys.path.insert(0, str(WS / "tools/ModJar"))
import client  # noqa: E402
import slots  # noqa: E402

_spec = importlib.util.spec_from_file_location("modjar_smoke", WS / "tools/ModJar" / "smoke.py")
ms = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(ms)

PLAYER = ("Farmer", "5e1dcaa0-0000-4000-8000-00000000fa01")
Y = 100


def jar(mc: str) -> Path:
    version = re.search(r"^mod\.version=(.+)$", (ROOT / "gradle.properties").read_text(), re.M).group(1).strip()
    j = ROOT / "versions" / f"{mc}-fabric" / "build/libs" / f"harvestsweep-{version}+{mc}-fabric.jar"
    if not j.is_file():
        sys.exit(f"no {j.name}: build it first")
    return j


class JitterProxy:
    """listen -> server, both directions delayed by random 0..jitter ms per piece, order kept, chunks cut into pieces."""

    def __init__(self, listen: int, target: int, jitter_ms: int, latency_ms: int = 0):
        self.listen, self.target, self.jitter = listen, target, jitter_ms / 1000
        self.delay = latency_ms / 2000
        self.pieces = 0
        self.loop = asyncio.new_event_loop()
        self.ready = threading.Event()
        threading.Thread(target=self._run, daemon=True).start()
        self.ready.wait(10)

    def _run(self):
        asyncio.set_event_loop(self.loop)
        server = self.loop.run_until_complete(asyncio.start_server(self._handle, "127.0.0.1", self.listen))
        self.server = server
        self.ready.set()
        self.loop.run_forever()

    async def _timed(self, r, w):
        """Fixed one-way delay (half the round trip) per chunk, order kept; the pieces and jitter apply on the way out."""
        q = asyncio.Queue()

        async def reader():
            try:
                while data := await r.read(65536):
                    await q.put((self.loop.time() + self.delay, data))
            except (ConnectionError, asyncio.CancelledError):
                pass
            await q.put(None)

        task = asyncio.ensure_future(reader())
        try:
            while (item := await q.get()) is not None:
                due, data = item
                wait = due - self.loop.time()
                if wait > 0:
                    await asyncio.sleep(wait)
                i = 0
                while i < len(data):
                    n = random.choice([1, 3, 17, 64, 400, len(data)])
                    w.write(data[i:i + n])
                    await w.drain()
                    i += n
                    self.pieces += 1
                    if self.jitter:
                        await asyncio.sleep(random.random() * self.jitter)
        except (ConnectionError, asyncio.CancelledError):
            pass
        finally:
            task.cancel()
            try:
                w.close()
            except Exception:
                pass

    async def _pipe(self, r, w):
        if self.delay:
            return await self._timed(r, w)
        try:
            while data := await r.read(65536):
                i = 0
                while i < len(data):
                    n = random.choice([1, 3, 17, 64, 400, len(data)])
                    w.write(data[i:i + n])
                    await w.drain()
                    i += n
                    self.pieces += 1
                    if self.jitter:
                        await asyncio.sleep(random.random() * self.jitter)
        except (ConnectionError, asyncio.CancelledError):
            pass
        finally:
            try:
                w.close()
            except Exception:
                pass

    async def _handle(self, cr, cw):
        try:
            sr, sw = await asyncio.open_connection("127.0.0.1", self.target)
        except OSError:
            cw.close()
            return
        await asyncio.gather(self._pipe(cr, sw), self._pipe(sr, cw))

    def stop(self):
        self.loop.call_soon_threadsafe(self.loop.stop)


class Server:
    def __init__(self, work: Path, cmd: list[str], port: int, mods: list[Path]):
        shutil.rmtree(work, ignore_errors=True)
        (work / "mods").mkdir(parents=True)
        (work / "tmp").mkdir()
        (work / "eula.txt").write_text("eula=true\n")
        (work / "server.properties").write_text(
            f"online-mode=false\nserver-ip=127.0.0.1\nserver-port={port}\nlevel-type=minecraft\\:flat\ngenerate-structures=false\n"
            "view-distance=6\nsimulation-distance=6\nspawn-protection=0\ndifficulty=peaceful\npause-when-empty-seconds=0\n"
            "allow-flight=false\nwhite-list=false\nenforce-whitelist=false\nsync-chunk-writes=false\n")
        for m in mods:
            shutil.copy(m, work / "mods")
        self.log = work / "server.log"
        self.out = open(self.log, "w")
        self.proc = subprocess.Popen(cmd, cwd=work, stdin=subprocess.PIPE, stdout=self.out, stderr=subprocess.STDOUT, text=True)

    def send(self, *lines):
        for l in lines:
            self.proc.stdin.write(l + "\n")
        self.proc.stdin.flush()

    def text(self) -> str:
        return self.log.read_text(errors="replace")

    def wait(self, pattern: str, timeout: float):
        end = time.time() + timeout
        while time.time() < end:
            m = re.search(pattern, self.text())
            if m:
                return m
            if self.proc.poll() is not None:
                return None
            time.sleep(0.25)
        return None

    def stop(self):
        try:
            self.send("stop")
            self.proc.wait(90)
        except Exception:
            self.proc.kill()
        self.out.close()


def wait_log(path: Path, pattern: str, timeout: float) -> bool:
    end = time.time() + timeout
    while time.time() < end:
        if path.exists() and re.search(pattern, path.read_text(errors="replace")):
            return True
        time.sleep(0.5)
    return False


def run(mc: str, port: int, jitter_ms: int, latency_ms: int = 0, mode: str = "mp-vanilla") -> tuple[bool, list[str]]:
    work = HERE / ".work" / f"mp-{mc}"
    shutil.rmtree(work, ignore_errors=True)
    notes, ok, result = [], True, {}
    mod = jar(mc)
    with slots.slot("server", f"HarvestSweep mp {mc}"):
        srv = Server(work / "server", ms.command(mc, "fabric", work / "server"), port + 1, [mod, ms.fabric_api(mc)])
        proxy = None
        try:
            if not srv.wait(r"Done \(\d", 240):
                return False, ["server did not start"] + ms.tail(srv.log)
            proxy = JitterProxy(port, port + 1, jitter_ms, latency_ms)
            props = {"harvestsweep.selftest": str(work / "out-client"), "harvestsweep.selftest.mode": mode, "modtest.audit": "1"}

            def run_client():
                result["r"] = client.run(mc=mc, loader="fabric", out=work / "out-client", game=work / "game-client", mod_jars=[mod],
                                         fabric_api_jar=True, props=props, join=f"127.0.0.1:{port}",
                                         options={"fps": 60, "volume": 0.0, "render_distance": 6}, timeout=420,
                                         user=PLAYER[0], uuid=PLAYER[1], label="HarvestSweep mp client")

            t = threading.Thread(target=run_client)
            t.start()
            if not srv.wait(r"Farmer joined the game", 300):
                notes.append("FAIL the client never joined")
                ok = False
            else:
                srv.send("gamerule spawn_mobs false", "gamerule spawn_monsters false", "gamerule random_tick_speed 0", "gamerule advance_time false",
                         "time set 6000", "op Farmer", "gamemode survival Farmer", "forceload add -16 -16 16 24")
                srv.wait(r"force loaded|Marked", 60)
                time.sleep(6)
                srv.send(f"fill -14 {Y-1} -8 14 {Y} 20 minecraft:stone", f"fill -14 {Y+1} -8 14 {Y+6} 20 minecraft:air",
                         f"fill -10 {Y} 1 10 {Y} 13 minecraft:farmland[moisture=7]", f"fill -10 {Y+1} 1 10 {Y+1} 13 minecraft:wheat[age=7]",
                         f"tp Farmer 0.5 {Y+1} -0.5 0 35")
                t.join(600)
        finally:
            if proxy:
                proxy.stop()
            srv.stop()
    r = result.get("r")
    for x in (r["results"] if r else []):
        notes.append(("PASS " if x["pass"] else "FAIL ") + f"client/{x['name']}  {x.get('detail', '')}")
        ok &= bool(x["pass"])
    if not r or not r["results"]:
        ok = False
        notes.append("FAIL client: no results" + (f" ({'; '.join(r['notes'])})" if r else ""))
    notes.append(f"INFO proxy cut the traffic into {proxy.pieces if proxy else 0} pieces, jitter up to {jitter_ms} ms, round trip +{latency_ms} ms")
    stext = srv.text()
    for who, why in re.findall(r"(Farmer) lost connection: (.*)", stext):
        if "Disconnected" not in why and "Server closed" not in why:
            ok = False
            notes.append(f"FAIL server: {who} dropped: {why[:200]}")
    wrongly = len(re.findall(r"Farmer moved wrongly", stext))
    notes.append(("PASS " if wrongly <= 5 else "FAIL ") + f"server/not_corrected  {wrongly} 'moved wrongly'")
    ok &= wrongly <= 5
    for line in stext.splitlines():
        if ms.PROBLEM.search(line) and not any(re.search(n, line) for n in ms.NOISE) and "Can't keep up" not in line:
            ok = False
            notes.append("FAIL SERVER LOG " + line.strip()[:220])
    return ok, notes


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--mc", default="26.3")
    ap.add_argument("--port", type=int, default=25681)
    ap.add_argument("--jitter-ms", type=int, default=80)
    ap.add_argument("--latency-ms", type=int, default=0, help="fixed round-trip delay added by the proxy")
    ap.add_argument("--mode", default="mp-vanilla", help="client script: mp-vanilla (wire-equal to vanilla) or mp-modded (prediction and stalk timing)")
    a = ap.parse_args()
    ok, notes = run(a.mc, a.port, a.jitter_ms, a.latency_ms, a.mode)
    for n in notes:
        print(n)
    print(f"mp {a.mc}: {'PASS' if ok else 'FAIL'}")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
