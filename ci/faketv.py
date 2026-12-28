"""Stands in for a Google TV: same messages as the real remote service, with home-made certificates on both sides."""
import hashlib, os, socket, sys, threading, time
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import NameOID
from OpenSSL import SSL, crypto
import datetime
from google.protobuf.internal.encoder import _VarintBytes
from androidtvremote2 import polo_pb2 as P, remotemessage_pb2 as R
key = rsa.generate_private_key(65537, 2048); nm = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "atvremote/test")]); now = datetime.datetime(2020, 1, 1)
cert = x509.CertificateBuilder().subject_name(nm).issuer_name(nm).public_key(key.public_key()).serial_number(1000).not_valid_before(now).not_valid_after(datetime.datetime(2040, 1, 1)).sign(key, hashes.SHA256())
ctx = SSL.Context(SSL.TLS_SERVER_METHOD); ctx.use_privatekey(crypto.PKey.from_cryptography_key(key)); ctx.use_certificate(crypto.X509.from_cryptography(cert))
ctx.set_verify(SSL.VERIFY_PEER | SSL.VERIFY_FAIL_IF_NO_PEER_CERT, lambda *a: True); ctx.set_session_id(b"tv")
key2 = rsa.generate_private_key(65537, 2048); cert2 = x509.CertificateBuilder().subject_name(nm).issuer_name(nm).public_key(key2.public_key()).serial_number(7).not_valid_before(now).not_valid_after(datetime.datetime(2040, 1, 1)).sign(key2, hashes.SHA256())
ctx2 = SSL.Context(SSL.TLS_SERVER_METHOD); ctx2.use_privatekey(crypto.PKey.from_cryptography_key(key2)); ctx2.use_certificate(crypto.X509.from_cryptography(cert2)); ctx2.set_verify(SSL.VERIFY_PEER | SSL.VERIFY_FAIL_IF_NO_PEER_CERT, lambda *a: True); ctx2.set_session_id(b"tv2")
known = set(); tv = {"on": True, "vol": 5}
def log(*a): print(*a, flush=True)
def rd(c):
    n = k = 0
    while True:
        b = c.recv(1)[0]; n |= (b & 127) << k; k += 7
        if b < 128: break
    d = b""
    while len(d) < n: d += c.recv(n - len(d))
    return d
def wr(c, m): d = m.SerializeToString(); c.sendall(_VarintBytes(len(d)) + d)
def big(n): return n.to_bytes((n.bit_length() + 7) // 8, "big")
def fp(c): return hashlib.sha256(c.get_peer_certificate().to_cryptography().public_bytes(serialization.Encoding.DER)).hexdigest()
def pairing(c):
    def ok(): m = P.OuterMessage(); m.protocol_version = 2; m.status = P.OuterMessage.STATUS_OK; return m
    a, b = c.get_peer_certificate().to_cryptography().public_key().public_numbers(), key.public_key().public_numbers()
    while True:
        m = P.OuterMessage(); m.ParseFromString(rd(c)); o = ok(); assert m.status == 200 and m.protocol_version == 2, m
        if m.HasField("pairing_request"): log("PAIR from", m.pairing_request.client_name, m.pairing_request.service_name); o.pairing_request_ack.SetInParent()
        elif m.HasField("options"):
            assert m.options.input_encodings[0].type == 3 and m.options.input_encodings[0].symbol_length == 6
            e = o.options.output_encodings.add(); e.type = 3; e.symbol_length = 6; o.options.preferred_role = 1
        elif m.HasField("configuration"):
            nonce = os.urandom(2); h = hashlib.sha256(big(a.n) + big(a.e) + big(b.n) + big(b.e) + nonce).digest()
            open("tvcode.txt", "w").write((h[:1] + nonce).hex().upper()); log("CODE shown"); o.configuration_ack.SetInParent()
        elif m.HasField("secret"):
            good = m.secret.secret == h; log("SECRET", good)
            if good: known.add(fp(c)); o.secret_ack.secret = h
            else: o.status = 402
        wr(c, o)
def remote(c):
    if fp(c) not in known: log("STRANGER refused"); c.close(); return
    log("REMOTE connected")
    def m(): return R.RemoteMessage()
    def vol(): x = m(); x.remote_set_volume_level.volume_max = 30; x.remote_set_volume_level.volume_level = tv["vol"]; x.remote_set_volume_level.volume_muted = False; wr(c, x)
    def st(): x = m(); x.remote_start.started = tv["on"]; wr(c, x)
    x = m(); x.remote_configure.code1 = 639; x.remote_configure.device_info.model = "QM"; x.remote_configure.device_info.vendor = "SAMPO"; wr(c, x)
    def pings():
        try:
            while True: time.sleep(5); x = m(); x.remote_ping_request.val1 = 8; wr(c, x)
        except Exception: pass
    threading.Thread(target=pings, daemon=True).start()
    while True:
        i = m(); i.ParseFromString(rd(c)); f = [d.name for d, _ in i.ListFields()][0]
        if f == "remote_configure": log("CONFIG", i.remote_configure.code1); x = m(); x.remote_set_active.active = 639; wr(c, x)
        elif f == "remote_set_active": st(); vol(); x = m(); x.remote_ping_request.val1 = 7; wr(c, x)
        elif f == "remote_ping_response": log("PONG", i.remote_ping_response.val1)
        elif f == "remote_key_inject":
            k = i.remote_key_inject; name = R.RemoteKeyCode.Name(k.key_code); assert k.direction == R.RemoteDirection.SHORT
            if k.key_code in (24, 25): time.sleep(.04); tv["vol"] = max(0, min(30, tv["vol"] + (1 if k.key_code == 24 else -1))); vol()
            if k.key_code in (26, 177): tv["on"] = not tv["on"]; st()
            if k.key_code == 223: tv["on"] = False; st()
            if k.key_code == 224 and not tv["on"]: tv["on"] = True; st()
            log("KEY", name, "vol", tv["vol"], "on", tv["on"])
        elif f == "remote_app_link_launch_request": log("LINK", i.remote_app_link_launch_request.app_link)
        else: log("??", f)
def serve(port, f):
    s = socket.socket(); s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); s.bind(("0.0.0.0", port)); s.listen(20)
    def one(c):
        try: x = SSL.Connection(ctx if port == 6467 else ctx2, c); x.set_accept_state(); x.do_handshake()
        except Exception as e: return
        try: f(x)
        except (SSL.Error, IndexError): log("closed", port)
        except Exception as e: log("ERROR", port, repr(e))
    while True: c, _ = s.accept(); threading.Thread(target=one, args=(c,), daemon=True).start()
def hand():                     # the real remote control in somebody's hand
    while True:
        time.sleep(.2)
        if os.path.exists("tvon"): os.remove("tvon"); tv["on"] = True; log("HAND on")
threading.Thread(target=hand, daemon=True).start()
threading.Thread(target=serve, args=(6467, pairing), daemon=True).start(); serve(6466, remote)
