from playwright.sync_api import sync_playwright
import json
BASE="http://127.0.0.1:5173"; SEQ="4afae1cf-9018-472d-ac05-bacc88362569"
with sync_playwright() as p:
    b=p.chromium.launch(args=["--no-sandbox"]); pg=b.new_page(viewport={"width":1600,"height":900})
    pg.goto(f"{BASE}/login"); pg.fill('input[placeholder="请输入用户名"]',"admin"); pg.fill('input[placeholder="请输入密码"]',"admin123"); pg.click("button.submit"); pg.wait_for_timeout(1500)
    # preset big arrow settings in localStorage before app boot? apply after goto via UI
    pg.goto(f"{BASE}/workspace/sequence/{SEQ}?frame=24"); pg.wait_for_selector(".ws-header",timeout=20000); pg.wait_for_timeout(4000)
    pg.locator('.ws-header button[title="设置"]').click(); pg.wait_for_timeout(700)
    pg.locator(".cat-rail .cat-btn", has_text="标注设置").click(); pg.wait_for_timeout(300)
    row=pg.locator(".section-body .row", has_text="箭头颜色")
    row.locator(".el-color-picker__trigger").click(); pg.wait_for_timeout(600)
    pg.locator('.el-color-predefine__color-selector[aria-label="选择 #ff4d4f 作为颜色"]').click(); pg.wait_for_timeout(200)
    pg.locator(".el-color-picker-panel .el-button").last.click(); pg.wait_for_timeout(400)
    len_row=pg.locator(".section-body .row", has_text="箭头长度"); rb=len_row.locator(".el-slider__runway").bounding_box()
    pg.mouse.click(rb["x"]+rb["width"]*0.98, rb["y"]+rb["height"]/2); pg.wait_for_timeout(200)
    wid_row=pg.locator(".section-body .row", has_text="箭头粗细"); wb=wid_row.locator(".el-slider__runway").bounding_box()
    pg.mouse.click(wb["x"]+wb["width"]*0.95, wb["y"]+wb["height"]/2); pg.wait_for_timeout(300)
    print("stored:", {k:v for k,v in json.loads(pg.evaluate("localStorage.getItem('pclabel_viewer_settings')")).items() if k.startswith("arrow")})
    pg.mouse.move(650, 400)
    for _ in range(10):
        pg.mouse.wheel(0, -150); pg.wait_for_timeout(100)
    pg.wait_for_timeout(800)
    pg.screenshot(path="/tmp/big_on.png", clip={"x":300,"y":150,"width":700,"height":500})
    pg.locator(".section-body .row", has_text="箭头显示").locator(".el-switch").click()
    pg.wait_for_timeout(800)
    pg.screenshot(path="/tmp/big_off.png", clip={"x":300,"y":150,"width":700,"height":500})
    b.close()
