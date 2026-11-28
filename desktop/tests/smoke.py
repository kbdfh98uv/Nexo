import subprocess, sys, urllib.request, urllib.error
p = subprocess.Popen([sys.argv[1], "--port", "0", "--no-browser"], stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True, encoding="utf-8")
try:
    p.stdout.readline()
    url = p.stdout.readline().strip().split("#")[0]
    assert url.startswith("http://127.0.0.1:"), url
    with urllib.request.urlopen(url, timeout=10) as r:
        assert b"NexoAI" in r.read()
    try:
        urllib.request.urlopen(urllib.request.Request(url+"api/gemini/model:generateContent", data=b"{}"),timeout=10)
        raise AssertionError("Unauthenticated relay accepted")
    except urllib.error.HTTPError as e:
        assert e.code == 403
finally:
    p.terminate()
    try:
        p.wait(timeout=10)
    except subprocess.TimeoutExpired:
        p.kill()
