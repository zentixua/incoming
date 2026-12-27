"""PortableMC as `python -m portablemc`, but its downloads go through HTTPS_PROXY when there is one: a cloud session
has no other way out, and PortableMC opens its connections itself.
"""
from http.client import HTTPSConnection
import os
import ssl
import sys
from urllib.parse import urlsplit

import portablemc.download as download
from portablemc.cli import main


class Tunnelled(HTTPSConnection):
    def __init__(self, host, port=None, context=None):
        proxy = urlsplit(os.environ["HTTPS_PROXY"])
        super().__init__(proxy.hostname, proxy.port, context=ssl.create_default_context(cafile=os.environ.get("SSL_CERT_FILE")))
        self.set_tunnel(host, port or 443)


if __name__ == "__main__":
    if os.environ.get("HTTPS_PROXY"):
        download.HTTPSConnection = Tunnelled
    main(sys.argv[1:])
