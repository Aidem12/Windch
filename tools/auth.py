"""Simple authentication (no HiChain) of the Honor/Huawei watch.

DIGEST_SECRET constants taken from Gadgetbridge's open source code (AGPL), used
here to interoperate with one's own device. The digest was reproduced exactly
against the real capture: see the check at the end (phone's and watch's digest).

The digest does NOT depend on any key created during pairing: only on a public
constant from the manufacturer and on the two nonces (serverNonce + clientNonce).
"""
import hmac
import hashlib
import os
import struct

DIGEST_SECRET = {
    1: bytes.fromhex('70fb6c24035fdb552f38898aeede3f69'),
    2: bytes.fromhex('93acdef76acb09857dbfe5261aabcd78'),
    3: bytes.fromhex('9c2763a9cce134766de3ff61182005 53'.replace(' ', '')),
}
MSG_RESPONSE = bytes.fromhex('0110')          # the watch's constant (matches Gadgetbridge)


def _secret(auth_version):
    return DIGEST_SECRET.get(auth_version if auth_version in (1, 2) else 3,
                             DIGEST_SECRET[1])


def _hmac(k, m):
    return hmac.new(k, m, hashlib.sha256).digest()


def digest(secret, msg2, server_nonce, client_nonce):
    """Chained HMAC-SHA256; returns 32 bytes (the ones that travel in the frame)."""
    nonce = server_nonce + client_nonce
    step1 = _hmac(secret + msg2, nonce)
    return _hmac(step1, nonce)[:32]


def challenge_msg(auth_version):
    """Message constant of the client's CHALLENGE. In the captured firmware it is
    authVersion<<8 (0x0400 for authVersion 4); Gadgetbridge uses 0x0100."""
    return struct.pack('>H', auth_version << 8)


def make_client_nonce():
    return os.urandom(16)


def client_challenge(auth_version, server_nonce, client_nonce, secret=None):
    s = secret or DIGEST_SECRET[1]          # the captured watch validates with v1
    return digest(s, challenge_msg(auth_version), server_nonce, client_nonce)


def expected_watch_response(auth_version, server_nonce, client_nonce, secret=None):
    s = secret or DIGEST_SECRET[1]
    return digest(s, MSG_RESPONSE, server_nonce, client_nonce)


# ---- self-check against the real capture -----------------------------
def _selftest():
    sn = bytes.fromhex('596dbb064c16a301c16d8105b318b802')
    cn = bytes.fromhex('38ff8bbebf14b7411f2218c358b1edc8')
    reto = bytes.fromhex('ba3c4be6ec9812b5d93333340b6b7874ac1cf56db22d3bb83812830fe7a82d76')
    resp = bytes.fromhex('0bc8bfcc72e978405507e247389f5dd4d4e16d5d9f3f90e64d08ca6bd6651b53')
    assert client_challenge(4, sn, cn) == reto, 'desafio no reproduce la captura'
    assert expected_watch_response(4, sn, cn) == resp, 'respuesta no reproduce la captura'
    return True


if __name__ == '__main__':
    print('auth self-test contra captura real:', _selftest())
