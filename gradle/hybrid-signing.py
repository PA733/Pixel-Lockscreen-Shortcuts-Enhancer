"""Sign and verify an Android 17 APK using the existing release keystores."""

import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory


def main():
    jdk, jar, source, output = map(Path, sys.argv[1:])
    signer = [jdk / "bin/java", "--enable-native-access=ALL-UNNAMED", "-jar", jar]
    if not jar.is_file():
        sys.exit("请先安装 Android SDK Build Tools 37.0.0。")

    keys = Path.home() / ".android/keystores"
    base = Path(os.environ.get("KEYGUARD_BASE_KEYSTORE", keys / "keyguard-shortcuts.p12"))
    alias = os.environ.get("KEYGUARD_BASE_ALIAS", "keyguard-shortcuts")
    hybrid = Path(os.environ.get("KEYGUARD_HYBRID_DIR", keys / "keyguard-shortcuts-hybrid"))
    password = "KEYGUARD_STORE_PASSWORD"
    if not os.environ.get(password):
        sys.exit(f"请在当前终端设置 {password}。")
    if not base.is_file():
        sys.exit(f"找不到基础密钥库 {base}。请设置 KEYGUARD_BASE_KEYSTORE。")

    def keystore(path, name):
        return ["--ks", path, "--ks-key-alias", name, "--ks-pass", "env:" + password]

    base_signer = keystore(base, alias)
    store = hybrid / "hybrid.p12"
    if not store.is_file():
        sys.exit(f"找不到 {store}。请检查 KEYGUARD_HYBRID_DIR 或恢复密钥库备份。")
    args = [*signer, "sign", "--hybrid-min-sdk-version", "37", "--v4-signing-enabled", "false",
            *base_signer]
    roles = ("classical", "pqc")
    for role in roles:
        args.extend(["--next-signer", *keystore(store, role), "--hybrid-signer-role", role,
                     "--signer-lineage", hybrid / f"{role}.lineage"])
    output.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=output.parent) as temp:
        signed = Path(temp) / output.name
        subprocess.run([*args, "--out", signed, source], check=True)
        report = subprocess.check_output([*signer, "verify", "--min-sdk-version", "37", "--verbose",
                                          "--print-certs", signed], text=True)
        verified = report.splitlines()
        for scheme in ("v3", "v3.2"):
            if f"Verified using {scheme} scheme (APK Signature Scheme {scheme}): true" not in verified:
                sys.exit(f"发布 APK 未通过 {scheme} 签名验证。\n" + report)
        # apksigner accepts an unrelated v3.0 signer even when both rotation proofs verify.
        for role in roles:
            lineage = subprocess.check_output([*signer, "lineage", "--in", hybrid / f"{role}.lineage",
                                               "--print-certs"], text=True)
            prefix = "Signer #1 in lineage certificate SHA-256 digest: "
            root = next((line[len(prefix):] for line in lineage.splitlines() if line.startswith(prefix)), None)
            if not root or f"V3.0 Signer: certificate SHA-256 digest: {root}" not in verified:
                sys.exit(f"基础签名证书与 {role}.lineage 的原发布证书不一致。")
        signed.replace(output)
    print(f"v3.2 混合签名验证通过：{output}")


if __name__ == "__main__":
    try:
        main()
    except subprocess.CalledProcessError as error:
        sys.exit(error.returncode)
