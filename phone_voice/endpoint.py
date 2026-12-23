import ipaddress
import os

HOST = str(ipaddress.IPv4Address(os.environ["VOICE_IP"]))
PORT = 18443
PATH = "/voice"
URL = f"https://{HOST}:{PORT}{PATH}"
