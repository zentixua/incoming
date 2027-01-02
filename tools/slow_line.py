"""The slow lines of tools/line.py: each player's own address (HOST), behind which the kernel's TCP goes through a tunnel that holds what the server sends to the player's rate and both ways back by half the round trip.

A tunnel and not `tc`: netem is not in every kernel, and a player who leaves and comes back keeps the line, for it goes by the address and not by the port. The server stays on 127.0.0.1.
Before the line a buffer of 256 KB, as a home router has: what does not fit is dropped, and TCP finds its rate by that. Needs root, or the user and network namespace of rigs.md.
"""
import collections
import fcntl
import heapq
import multiprocessing
import os
import select
import socket
import struct
import subprocess
import time

BUFFER = 262144
NET, LOCAL = "10.77.0.", socket.inet_aton("127.0.0.1")
CLIENT = socket.inet_aton(NET + "1")


def host(i):
    """Where player i finds the server."""
    return f"{NET}{i + 10}"


def readdress(packet, src, dst):
    """The packet with other ends; the sums of IP and of TCP are put right by the difference (RFC 1624)."""
    out = bytearray(packet)
    change = sum(struct.unpack("!4H", src + dst)) - sum(struct.unpack("!4H", packet[12:20]))
    out[12:20] = src + dst
    for at in (10, (packet[0] & 15) * 4 + 16):
        s = (~struct.unpack_from("!H", out, at)[0] & 0xFFFF) + change
        while s < 0 or s > 0xFFFF:
            s = (s & 0xFFFF) + (s >> 16)
        struct.pack_into("!H", out, at, ~s & 0xFFFF)
    return bytes(out)


class Lines:
    def __init__(self, players):
        self.rates = multiprocessing.Array("d", 2 * players)  # bytes a second (0: no limit), seconds one way
        self.tun = os.open("/dev/net/tun", os.O_RDWR)
        name = struct.unpack("16sH22x", fcntl.ioctl(self.tun, 0x400454CA, struct.pack("16sH22x", b"line%d", 0x1001)))[0].strip(b"\0").decode()
        run = lambda *c: subprocess.check_call(["ip", *c])  # noqa: E731
        run("addr", "add", NET + "1/24", "dev", name)
        run("link", "set", name, "up", "txqueuelen", "10000")
        # the server listens on the loop alone
        open(f"/proc/sys/net/ipv4/conf/{name}/route_localnet", "w").write("1")
        self.process = multiprocessing.Process(target=self.carry, daemon=True)
        self.process.start()

    def set(self, i, mbit, trip=0):
        self.rates[2 * i], self.rates[2 * i + 1] = mbit * 1e6 / 8, trip / 2000

    def carry(self):
        os.set_blocking(self.tun, False)
        due, n, free = [], 0, collections.defaultdict(float)
        while True:
            left = due[0][0] - time.monotonic() if due else 1
            if left > 0:
                select.select([self.tun], [], [], left)
            for _ in range(64):
                try:
                    p = os.read(self.tun, 65536)
                except BlockingIOError:
                    break
                if p[0] >> 4 != 4 or p[9] != 6:
                    continue
                now, down = time.monotonic(), p[12:16] == LOCAL
                own = p[16:20]
                i = own[3] - 10
                if not 0 <= i < len(self.rates) // 2:
                    continue
                rate, at = self.rates[2 * i], now
                if down and rate:
                    if (free[i] - now) * rate > BUFFER:
                        continue
                    at = free[i] = max(now, free[i]) + len(p) / rate
                n += 1
                heapq.heappush(due, (at + self.rates[2 * i + 1], n, readdress(p, own, CLIENT if down else LOCAL)))
            now = time.monotonic()
            while due and due[0][0] <= now:
                try:
                    os.write(self.tun, heapq.heappop(due)[2])
                except OSError:
                    pass  # the other end is gone


if __name__ == "__main__":
    # the lines measured by themselves: rate and round trip as asked
    import threading
    lines, server = Lines(2), socket.create_server(("127.0.0.1", 0))
    lines.set(0, 2, 150)
    lines.set(1, 20, 40)

    def serve():
        while True:
            c = server.accept()[0]
            c.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            threading.Thread(target=lambda c=c: (c.recv(1), c.sendall(b"x"), c.recv(1), c.sendall(bytes(3_000_000)), c.close()), daemon=True).start()
    threading.Thread(target=serve, daemon=True).start()
    for i in (0, 1):
        c = socket.create_connection((host(i), server.getsockname()[1]))
        t = time.time()
        c.sendall(b"a")
        c.recv(1)
        trip, t, got = time.time() - t, time.time(), 0
        c.sendall(b"b")
        while part := c.recv(65536):
            got += len(part)
        print(f"player {i}: round trip {trip * 1000:.0f} ms, {got * 8e-6 / (time.time() - t):.1f} Mbit/s, {got} bytes whole")
