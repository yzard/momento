import hashlib
import json
import sys
import urllib.error
import urllib.request

base = "https://photos.zhuoyin.info"
for path in ("/", "/login", "/momento-android.apk", "/api/v1/user/authenticate", "/api/v1/timeline/list", "/api/v1/trash/list", "/api/v1/admin/file-operations/list"):
    api = path.startswith("/api/")
    request = urllib.request.Request(base + path, data=b"{}" if api else None,
                                     headers={"Content-Type":"application/json"} if api else {})
    try:
        response = urllib.request.urlopen(request, timeout=20)
    except urllib.error.HTTPError as err:
        response = err
    with response:
        body = response.read()
        media_type = response.headers.get_content_type()
        if api:
            detail = json.loads(body).get("detail")
            print(path, response.status, media_type, "JSON authentication error" if detail else "no JSON detail")
            if response.status != 401 or not detail:
                sys.exit(1)
        elif path.endswith(".apk"):
            digest = hashlib.sha256(body).hexdigest()
            print(path, response.status, len(body), digest)
            if response.status != 200 or digest != sys.argv[1]:
                sys.exit(1)
        else:
            app = b'id="root"' in body
            print(path, response.status, media_type, "app root present" if app else "app root missing")
            if response.status != 200 or not app:
                sys.exit(1)
