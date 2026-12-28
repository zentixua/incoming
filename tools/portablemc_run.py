"""PortableMC as `python -m portablemc`, but its downloads go through HTTPS_PROXY when there is one: a cloud session
has no other way out, and PortableMC opens its connections itself. `--server world:<folder in saves>` opens that world, for which it has no option.
"""
from http.client import HTTPSConnection
import os
import ssl
import sys
from urllib.parse import urlsplit

import portablemc.download as download
from portablemc.cli import main
from portablemc.standard import Version


class Tunnelled(HTTPSConnection):
    def __init__(self, host, port=None, context=None):
        proxy = urlsplit(os.environ["HTTPS_PROXY"])
        super().__init__(proxy.hostname, proxy.port, context=ssl.create_default_context(cafile=os.environ.get("SSL_CERT_FILE")))
        self.set_tunnel(host, port or 443)


joins = Version.set_quick_play_multiplayer


def enter(version, host, port=25565):
    if host.startswith("world:"):
        version.set_quick_play_singleplayer(host.removeprefix("world:"))
    else:
        joins(version, host, port)


if __name__ == "__main__":
    Version.set_quick_play_multiplayer = enter
    if os.environ.get("HTTPS_PROXY"):
        download.HTTPSConnection = Tunnelled
    main(sys.argv[1:])
