"""Test signing keys: a throw-away RSA pair, its JWKS, and tokens shaped like the ones identity-service issues."""
import time
import uuid

import jwt
from cryptography.hazmat.primitives.asymmetric import rsa
from jwt.algorithms import RSAAlgorithm

ISSUER, AUDIENCE = "https://auth.lanci.tn", "lanci-api"
STUDENT_PERMS = ["profile:own:read", "opportunity:browse", "ai:chat:use"]
BUSINESS_PERMS = ["profile:own:read", "opportunity:browse", "ai:brief:use"]


class Keys:
    def __init__(self, kid: str = "k1"):
        self.kid = kid
        self.private = rsa.generate_private_key(public_exponent=65537, key_size=2048)

    def jwks(self) -> dict:
        jwk = RSAAlgorithm.to_jwk(self.private.public_key(), as_dict=True)
        return {"keys": [{**jwk, "kid": self.kid, "use": "sig", "alg": "RS256"}]}

    def mint(self, sub: str | None = None, roles=("STUDENT",), perms=None, ttl: int = 900, **claims) -> str:
        now = int(time.time())
        body = {"iss": ISSUER, "aud": AUDIENCE, "sub": sub or str(uuid.uuid4()), "roles": list(roles),
                "perms": STUDENT_PERMS if perms is None else perms, "mfa": False, "iat": now, "exp": now + ttl,
                "jti": str(uuid.uuid4()), **claims}
        return jwt.encode(body, self.private, algorithm="RS256", headers={"kid": self.kid})
