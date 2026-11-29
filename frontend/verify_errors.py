from playwright.sync_api import sync_playwright
BASE="http://127.0.0.1:5173"; SEQ="4afae1cf-9018-472d-ac05-bacc88362569"
logs=[]
with sync_playwright() as p:
    b=p.chromium.launch(args=["--no-sandbox"]); pg=b.new_page(viewport={"width":1600,"height":900})
    pg.on("pageerror", lambda e: logs.append("PAGEERROR: "+str(e)))
    pg.on("console", lambda m: logs.append(f"{m.type}: {m.text}"))
    pg.goto(f"{BASE}/login"); pg.fill('input[placeholder="请输入用户名"]',"admin"); pg.fill('input[placeholder="请输入密码"]',"admin123"); pg.click("button.submit"); pg.wait_for_timeout(1500)
    pg.goto(f"{BASE}/workspace/sequence/{SEQ}?frame=24"); pg.wait_for_selector(".ws-header",timeout=20000); pg.wait_for_timeout(4000)
    pg.locator('.ws-header button[title="设置"]').click(); pg.wait_for_timeout(600)
    pg.locator(".cat-rail .cat-btn", has_text="标注设置").click(); pg.wait_for_timeout(300)
    pg.locator(".section-body .row", has_text="箭头显示").locator(".el-switch").click()
    pg.wait_for_timeout(800)
    print("\n".join(logs[-40:]))
    b.close()
