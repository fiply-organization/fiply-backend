import base64
import json
import sys
import time
import uuid

from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives.serialization import load_pem_private_key


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


key_path, out_path = sys.argv[1], sys.argv[2]
issuer = sys.argv[3] if len(sys.argv) > 3 else "https://api.fiply.local"
users = int(sys.argv[4]) if len(sys.argv) > 4 else 10000
key = load_pem_private_key(open(key_path, "rb").read(), password=None)
header = b64(json.dumps({"alg": "RS256", "typ": "JWT", "kid": "fiply-auth"}).encode())
now = int(time.time())
tokens = []
for n in range(1, users + 1):
    user_id = f"a0000000-0000-0000-0000-{n:012x}"
    claims = {"iss": issuer, "sub": user_id, "iat": now, "exp": now + 12 * 3600,
              "preferred_username": f"audit_{n}", "email": f"audit_{n}@example.com",
              "roles": ["USER"], "sid": str(uuid.uuid4())}
    signing_input = f"{header}.{b64(json.dumps(claims).encode())}"
    signature = key.sign(signing_input.encode(), padding.PKCS1v15(), hashes.SHA256())
    tokens.append({"user": user_id, "token": f"{signing_input}.{b64(signature)}"})
json.dump(tokens, open(out_path, "w"))
print(f"{len(tokens)} tokens -> {out_path}")
