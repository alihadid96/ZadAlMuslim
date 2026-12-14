#!/usr/bin/env bash
# يوقّع حزمة المحتوى بمفتاح صاحب التطبيق (يُحفظ خارج GitHub). يُشغَّل محلياً بعد كل إعادة بناء لـ zad.db.gz.
# الاستخدام: tools/sign_content.sh /path/to/content_signing_key.pem
set -euo pipefail
KEY="${1:?path to content_signing_key.pem}"
cd "$(dirname "$0")/.."
openssl dgst -sha256 -sign "$KEY" -out /tmp/zad.sig app/src/main/assets/zad.db.gz
base64 -w0 /tmp/zad.sig > tools/signatures/zad.db.gz.sig
openssl dgst -sha256 -verify tools/content_signing_pub.pem -signature /tmp/zad.sig app/src/main/assets/zad.db.gz
