import hashlib
import json
import pathlib
import subprocess
import tempfile
import urllib.error
import urllib.request
import os

origin = "https://photos.zhuoyin.info"
def request(path, **kwargs):
    try:
        return urllib.request.urlopen(urllib.request.Request(origin + path, **kwargs),timeout=60)
    except urllib.error.HTTPError as e:
        return e

for path in ["/", "/login"]:
    with request(path,headers={"Accept":"text/html"}) as response:
        assert response.status==200 and response.headers.get_content_type()=="text/html" and b"<html" in response.read().lower()
        print(path,200,"text/html")
for path in ["/api/v1/timeline/list","/api/v1/media/get-batch"]:
    with request(path,data=b"{}",headers={"Content-Type":"application/json"}) as response:
        assert response.status==401 and response.headers.get_content_type()=="application/json" and json.load(response)["detail"]
        print(path,401,"application/json")
local,=pathlib.Path("dist/android").glob("*.apk")
expected = hashlib.file_digest(local.open("rb"),"sha256").hexdigest()
with tempfile.TemporaryDirectory(dir=os.environ["TMPDIR"]) as tmp:
    path = pathlib.Path(tmp)/"public.apk"
    with request("/momento-android.apk") as response:
        assert response.status==200
        with path.open("wb") as output:
            import shutil
            shutil.copyfileobj(response,output)
    with path.open("rb") as f:
        actual = hashlib.file_digest(f,"sha256").hexdigest()
    assert actual==expected and local.stat().st_size==path.stat().st_size
    aapt = "/home/zyin/.local/share/receipt-master-android/build-tools/36.0.0/aapt"
    def version(file):
        return subprocess.check_output([aapt,"dump","badging",str(file)],text=True).splitlines()[0]
    line = version(path)
    assert line==version(local) and "versionCode='1000026'" in line and "versionName='1.0.26'" in line
    print("public APK",path.stat().st_size,actual,line)
