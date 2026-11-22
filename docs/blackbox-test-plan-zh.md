# HKUST Marketplace：可重用資料的黑箱測試流程

日期：2026-11-14（香港）。範圍：課程題目 `requirement.txt` 的 **Task 1.1–1.11、2.1–2.10、3.1–3.8 共 29 個子任務**，包括 H-Group 增強項目，並參照 `HKUST-Marketplace-Activity1-Group46.pdf` 的 G1–G5、UC-01–UC-27。課程題目及 Activity 1 原始資料另行保存，不包含在此程式倉庫中；執行程式不需要這些檔案。

這是**待執行的測試流程**，不是已通過的測試報告。操作只使用 UI、程式啟停、設定輸入及輸出檔案，不修改程式、資料庫內容或系統時間。預期結果以題目/PDF 為準；找不到要求的入口、實際結果不符時，記錄問題，不把現有行為自動當成正確答案。

2026-11-14 已納入 TA 回覆：最短借期以秒表示，最大借期可用天／小時；測試模式最短 5 秒，正常模式沿用 7200 秒。Seller 的最大借期必須涵蓋當前最短借期，**測試模式不再另加 2 小時的下界**，但也不要求 Seller 一定把最大值設成 5 秒。對「未接受而擬定結束時間已過」的邊界情況，依使用者選擇採 **auto reject**；TA 容許這個方案，而非規定所有組別必須選它。詳見 [TA 澄清與現行規則](ta-borrow-clarifications.md)。

Buyer 借用表單及 Seller 的 LEND counter 統一填 **Start + Days / Hours / Minutes / Seconds**，結束時間自動計算、即時更新且不可直接修改。下文 `end` 均指畫面計算出的時間，不是要手填的欄位。各借期單位均用非負整數；Hours=0–23、Minutes/Seconds=0–59，未列出的單位填0。`duration=5秒`即 Seconds=5；1分鐘須用 Minutes=1，不填 Seconds=60。儲存後仍是固定的 proposed start/end，接受時不重新起算借期。

## 使用方式與執行順序

- 依 **00 → 19** 執行；同一帳號、商品、訊息、交易會被後面步驟重用。帳號刪除、停用及不能恢復的操作集中在最後。
- `T1.5` 表示題目的 Task 1.5；不是本文件第 1.5 步。每列均附對應 Task。
- 切換頁面後按 **Refresh**，再判斷結果；聊天用其 **Refresh**。只在要求測「過期畫面」的步驟故意不刷新。
- 篩選測完恢復 All、清空搜尋與日期，避免把舊篩選造成的空表誤認為資料遺失。
- Marketplace 改搜尋/篩選後按 **Search / refresh**；一般表格會自動套用選項，Seller Stats 要按 **Apply & save dashboard**。
- 所有時間均是 **香港時間**。`N` 是執行該步當下的時間；例子日期不能照抄成過去。借用接受時開始時間也必須仍未過。只有開始時間過去不會自動拒絕；最新提案的結束時間到達後，未接受的 PENDING / COUNTERED LEND 才自動 REJECTED。
- 結果記為 `PASS / FAIL / BLOCKED / NOT RUN`，記下步驟 ID。不要因一項失敗重新建立所有帳號；按本文的恢復說明繼續不依賴它的部分。
- 完整流程含等價類、主要邊界及錯誤流程，不是對所有可能輸入做窮舉。額外長時間/重複門檻項目獨立列出。

### 最少帳號與視窗

所有新帳號初始密碼均為 **`CampusTest!2026`**；這些只用於隔離的測試資料庫。

| 代號 | Account type / 級別 | Username | Full name | 建立方式與重用目的 |
|---|---|---|---|---|
| A0 | ADMIN / SUPER_ADMIN | `admin@ust.hk` | 預置管理員 | 新資料庫預置，密碼 `AdminDemo!2026`；審核、驗證身份、建立其他角色、最後清理 |
| B1 | BUYER | `bb14_buyer1` | `BB14 Buyer One` | 公開註冊；主要交易、五個配額、借用、歷史、匿名評價 |
| S1 | SELLER | `bb14_seller1` | `BB14 Seller One` | 公開註冊；主要商品、請求、統計、AI，最後測刪除後歷史保留 |
| B2 | BUYER | `bb14_buyer2` | `BB14 Buyer Two` | A0 建立；競爭出價、搶 Giveaway、helpful、隔離及停用/刪除 |
| S2 | SELLER | `bb14_seller2` | `BB14 Seller Two` | A0 建立；第二賣家篩選、管理員代發、不同賣家隔離 |
| A1 | ADMIN / ADMIN | `bb14_admin1` | `BB14 Ordinary Admin` | A0 建立；普通管理員、層級限制、管理員 profile |

常駐四個程式視窗：`W-A=A0`、`W-S=S1`、`W-B1=B1`、`W-B2=B2`。需要 S2/A1 時暫時切換對應視窗再切回。只有密碼撤銷及正常模式邊界檢查短暫需要額外視窗。無須為每一個 Task 重新建立帳號。

### 素材

此工作區已準備 [blackbox-assets-20261114](zh/blackbox-assets-20261114/)。該資料夾在既有 `docs/zh/` 忽略範圍內，**只推送本 MD 不會自動包含素材**；分享流程時可另附素材，或依下表準備同類檔案。素材均為人工測試資料，不是真實商品/密鑰。

| 檔案 | 用途 |
|---|---|
| `photo-1.png`、`photo-2.jpg`、`photo-3.png` … `photo-7.png` | 7 張不同編號的合成圖片；測兩種格式、6 張上限、封面、刪圖、預覽 |
| `size-exact-5MiB.png` | 可解碼 PNG，檔案恰為 5,242,880 bytes；測 <=5 MiB 邊界 |
| `size-over-5MiB.png` | 可解碼 PNG，5,242,881 bytes；測超過 1 byte |
| `over-25MP.png` | 5001×5000 pixels，檔案小於 5 MiB；測獨立像素上限 |
| `fake-image.png` | 副檔名 PNG、內容為純文字；測實際格式驗證 |
| `wrong-extension.gif` | 真 GIF；測副檔名限制；選檔器可能先阻止選取 |
| `password-128.txt` / `password-129.txt` | 強度條件齊全的 128 / 129 字元密碼；只複製檔案文字，不含換行 |
| `title-161.txt` / `description-5001.txt` | 過長標題/說明，配合其刪去最後 1 字元的邊界 |
| `message-4000.txt` / `message-4001.txt` | 有 `BB14-END` 結尾標記的長訊息，測上限及可讀性 |

## 00．隔離環境與記錄

在實際含 `pom.xml` 的 `HKUST-Marketplace` 目錄開 PowerShell。**不要刪正式 `data/marketplace.db`**。本流程另用 `data/blackbox-20261114.db`；若該檔已存在，改用新名稱並讓所有視窗採相同名稱，避免混入上次資料。

```powershell
# 初次先關閉本專案程式，避免清理正在執行的產物。
$env:JAVA_HOME = 'D:\Java_env_comp3111'   # 其他機器換成實際 JDK 21+ 路徑
.\mvnw.cmd clean compile

# 之後在四個 PowerShell 視窗各執行同一條命令；不要再同時 clean。
.\mvnw.cmd '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=true' javafx:run
```

首次下載依賴需網路。整輪統一用 Maven 啟動，避免 IDE 與 Maven 同時改寫編譯產物。後面的 `start.cmd` 一詞均以**上述指定測試 DB 的命令**代替；直接雙擊預設 `start.cmd` 會開正式 DB。

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 00.01 | 開第一個視窗，記下 Git commit、JDK、測試 DB 路徑、系統香港日期、測試員 | 日後可重現相同版本；沒有接觸正式資料 | 技術/提交要求 |
| 00.02 | 保留一個測試記錄檔，欄位用本文最後的結果模板；建立本機證據輸出資料夾 | 截圖/匯出均保存於同一輪；不能把測試密碼誤用為真實密碼 | 提交要求 |
| 00.03 | 在登入角色選單查看選項及註冊入口 | BUYER/SELLER/ADMIN 可登入；公開註冊只有 BUYER/SELLER，沒有 ADMIN | T1.1、T2.1、T3.1 |

## 01．在同一表單完成註冊的正負測試

從 **Create buyer / seller account** 開始。每次失敗後留在同一表單，只修正該欄；其他欄先固定為有效資料，避免另一個錯誤掩蓋本次條件。

先確認角色對應欄位：BUYER 只顯示 **Residence hall / off-campus (optional, used for meet-up suggestions)**；SELLER 只顯示 **Preferred meet-up locations (optional)** 和 **Seller bio (optional)**。在同一表單來回切換角色，隱藏欄位不應留下空白版面；已輸入內容可保留供切回使用，但註冊時只儲存最後角色的適用欄位。此檢查對應 T1.1、T2.1／UC-04、UC-15，不需要額外建立帳號。

| ID | 視窗 / 操作與具體輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 01.01 | 建 B1：type=BUYER，username=`bb14_buyer1`，Full name 空白，兩個密碼先填 `CampusTest!2026`；Create account | 拒絕空姓名，不建立帳號；填回 `BB14 Buyer One` | T1.1 |
| 01.02 | username 依次填空白、`ab`、`bb14 buyer`、`測試買家`，每次按 Create account | 分別拒絕；欄位資料可修正，不跳到成功登入 | T1.1 |
| 01.03 | username 改回 B1；Password/Confirm=`Aa1!xxxxxxx`（11 字元） | 拒絕過短，強度提示說明問題 | T1.1 |
| 01.04 | 兩個密碼依次都填 `campustest!2026`、`CAMPUSTEST!2026`、`CampusTest!xxxx`、`CampusTest2026` | 分別拒絕缺大寫、小寫、數字、符號 | T1.1 |
| 01.05 | 兩個密碼=`Campus Test!2026`；再試 `password-129.txt` 內容 | 拒絕空白字元與超過 128 字元 | T1.1 |
| 01.06 | Password=`CampusTest!2026`，Confirm=`CampusTest!2027` | 拒絕不一致，不建立帳號 | T1.1 |
| 01.07 | 改回兩個 `CampusTest!2026`；Residence 空白；Create account | B1 建立成功，optional Residence 不阻止註冊 | T1.1 |
| 01.08 | 再開註冊，username=`BB14_BUYER1`，其他有效 | 拒絕大小寫不同的重複帳號；B1 原資料不改 | T1.1 |
| 01.09 | 切 SELLER，username 仍 `bb14_buyer1`，姓名填 `BB14 Seller One`，有效密碼 | 拒絕跨角色重複 username | T1.1、T2.1 |
| 01.10 | 改成 S1；Seller bio / Preferred meet-up locations 先留空。依次重測空姓名、弱密碼、confirm 不同，再修正 | Seller 同樣驗證，不因角色不同繞過 | T2.1 |
| 01.11 | S1 有效必填資料、兩項 optional 留空，按 Create account；再嘗試用 `admin@ust.hk` 註冊 Buyer | S1 成功，證明 Bio/meet-up 可選；與預置 Admin 重名被拒絕。16.03再填入Bio/locations | T2.1、T1.1、T3.1 |
| 01.12 | W-B1：以不存在 username、B1 錯密碼、B1 + SELLER 角色分別登入；最後用正確 BUYER 登入 | 前三次失敗；最後成功進 Buyer，沒有 Seller/Admin 操作 | T1.2 |
| 01.13 | W-S：S1 錯密碼；S1 + BUYER；最後正確 SELLER | 錯誤失敗，正確成功進 Seller | T2.2 |
| 01.14 | W-A：Admin 錯密碼、正確帳密但 BUYER 角色、最後 ADMIN + `AdminDemo!2026` | 只有最後成功；預置管理員可用 | T3.1 |

## 02．用 Admin 建立其餘帳號，重用作後面測試

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 02.01 | A0 → Manage users → Add buyer / seller / admin；用 B1 username 嘗試新增 | 重複被拒絕，原帳號不變 | T3.3 |
| 02.02 | 同表單依次試空姓名、弱密碼、確認密碼不符；修正成 B2 表中資料並確認建立 | 無部分帳號；最後建立 B2 BUYER | T3.3 |
| 02.03 | 同入口建立 S2 SELLER、A1 ADMIN，均用表中的姓名和初始密碼 | 三個角色皆能由有權者建立；A1 顯示普通 Admin 級別 | T3.3（H） |
| 02.04 | Manage users 用 role=BUYER / SELLER / ADMIN、status=ACTIVE 篩選，再搜尋 `bb14_` | 每次只有對應帳號；恢復 All | T3.3（H） |
| 02.05 | A0 選 S1 → Edit selected user；name 不改，勾 HKUST Verified seller → Save → 先 Cancel、再確認 | 取消不改；確認後 S1 verified 為 Yes，之後 Buyer 卡片顯示 badge | T3.3、T1.3 |
| 02.06 | W-B2 以 B2 正確 BUYER 登入 | 可使用 Admin 建立的帳號；與 B1 是不同使用者 | T1.2、T3.3 |
| 02.07 | W-A 暫改登入 A1，查看 Manage users 的新增角色；嘗試編輯/停用 A0 | 可以管理 Buyer/Seller；沒有建立 ADMIN 的選項，管理其他 Admin 被拒絕 | T3.3（H）、UC-23 |
| 02.08 | A1 嘗試透過 Manage users 編輯自己的帳號；再回 A0 | 要求使用 Manage profile，不允許自己管理自己；A0 仍可登入 | T3.3、T3.4 |
| 02.09 | A0 選 S1 → View selected user | 新視窗顯示 seller bio、meet-up locations、狀態、建立／登入時間、listing／deal 數及最近活動；沒有密碼、password hash 或 session token | T3.3、UC-23 |
| 02.10 | S1 → Edit selected user，bio=`BB14 admin-edited bio.`、locations=`Library`，Save 並確認；重開詳情；B2 同樣編輯 residence=`Hall II` | 各自的適用欄位保存並可重查；其他角色資料不被覆寫 | T3.3、UC-23 |
| 02.11 | 分別開 B2、A1 的 Edit selected user，檢查後關閉 | Buyer／Admin 沒有 Verified seller checkbox、seller bio 或 seller meet-up 欄位；Buyer 有 residence | T3.3 |
| 02.12 | 將主視窗縮到最小尺寸，在 Manage users 列表向右捲到底，再還原視窗 | 橫向捲軸可用，最右欄仍可查看，沒有不可到達的欄位 | NFR、T3.3 |

## 03．只用 S01 草稿測表單、照片和三種 AI 風格

先不要建立其他商品，這樣失敗/取消是否留下多餘商品容易判斷。

介面名稱已拆分：Seller 的 **View details** 查看已儲存的實際狀態／日期／原因，**View as buyer** 查看已儲存內容的買家外觀；編輯器的 **Preview as buyer** 使用目前輸入。後兩者共用 Buyer preview 視窗，並分別標明 Saved／Unsaved。未公開商品的 posting time 應為 `YYYY-MM-DD HH:mm:ss (after approval)`，不是空白或當下捏造的日期。

| ID | S1 的操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 03.01 | Create listing，保持全空後關閉；回 My listings | 不應產生空白草稿 | T2.3、UC-16 |
| 03.02 | 再開表單，依次選 SELL、LEND、GIVEAWAY | SELL 只需價格；LEND 用 Days + Hours；GIVEAWAY 不需價格或借期；type 為第一選項 | T2.3 |
| 03.03 | 選 SELL，Item name=`BB14-S01 Calculus book #123`，Category=Books，Condition=USED，Location=Library，Price=`80`；Description 先空，Submit for review | 必填說明缺失被拒絕；不會變公開/PENDING；保留已輸入草稿 | T2.3 |
| 03.04 | Description=`Used calculus textbook. Intact pages. No notes. Meet at Library.`；將 title 換 `title-161.txt`，再將 description 換 `description-5001.txt` 逐項提交 | 拒絕 161 / 5001 字元；修回原資料後可繼續，不丟其他欄 | T2.3 |
| 03.05 | Price 逐項試空白、`-0.01`、`abc`、`80.001`、`1000000.01`，每次 Submit | 全部拒絕；最多兩位小數及範圍驗證明確；改回 `80` | T2.3 |
| 03.06 | Second category 選與主類相同 Books，Submit；再改 Stationery | 同類被拒絕；不同類可以保存，主類/次類後面可搜尋 | T2.3（H） |
| 03.07 | 空照片時 Preview as buyer | 未完成草稿可以零照片預覽，有 placeholder；沒有 ID、零借期或空 optional 標籤 | T2.3（H）、T1.4 |
| 03.07a | 其他欄位有效、仍無照片，Submit for review 並確認 | 要求至少一張合法照片，不轉為 PENDING；仍可儲存無圖 DRAFT | T2.3、UC-16 |
| 03.08 | Add photos：選 photo-1.png、photo-2.jpg；Preview photo 逐張查看 | 兩格式都可用，清單顯示原檔名及 Cover；原圖沒有被換掉 | T2.3（H） |
| 03.09 | 分別選 fake-image.png、size-over-5MiB.png、over-25MP.png、wrong-extension.gif | 拒絕偽裝內容、>5 MiB、>25 MP、不支援格式；GIF 若先被選檔器阻止也記錄此結果；照片清單不增加壞檔 | T2.3（H） |
| 03.10 | 選 size-exact-5MiB.png，成功後 Remove selected photo 移除 | 邊界檔可加入且可移除；原有兩張仍在 | T2.3（H） |
| 03.11 | 加入 photo-3…photo-6 共達 6 張，再嘗試 photo-7 | 6 張成功，7 張被拒絕，原 6 張不丟失 | T2.3（H） |
| 03.12 | 選 photo-2.jpg → Make cover；Preview as buyer，再查看全部照片 | 封面變為編號 2，所有 6 張各一份；只有一個商品標題、沒有重複封面 | T2.3（H）、T1.4 |
| 03.13 | 等待 >1 秒讓 auto-save 完成，關閉編輯器和 W-S 程式；用00章同 DB 命令重開登入S1，My listings → 選 S01 → Edit selected | DRAFT 的文字、兩分類、價格、照片及封面在程序重啟後還在 | T2.3（H） |
| 03.14 | 用原商品事實；style=short → Generate AI suggestion，等待，檢查文字後直接關閉 suggestion | **LLM 第 1 次**；文字與事實相關、較短；未 Apply 不改 description，不自動提交 | T2.4 |
| 03.15 | style=medium → Generate；在 suggestion 中加 `Meet at Library.`，Apply to description | **LLM 第 2 次**；可編輯，Apply 後回到表單、有確認、仍未提交 | T2.4 |
| 03.16 | style=detailed → Generate；檢查詳述後關閉 suggestion，不 Apply | **LLM 第 3 次**；較詳盡；先前 medium 編輯結果不被覆蓋。記錄任何捏造事實為 FAIL，不把幻覺當測試成功 | T2.4 |
| 03.17 | 為後面比較，把 Description 手動修回 03.04 的固定事實；Price=80、Second category=Stationery；Submit → Cancel | 保留最新 DRAFT；Admin 尚未有該次正式提交通知，Buyer 不見商品 | T2.3、T2.4 |
| 03.18 | 再 Submit 並確認 | 一筆 S01 變 PENDING；S1 有成功回饋；A0 收到待審通知 | T2.3、T2.8、T3.6 |

AI 網路/配額失敗時記為 BLOCKED，手動填回固定 description 即可繼續。**不要連按重試**；三種風格各最多一次。Task 2.4 不能因此標 PASS，但其他 Task 不必停做。

## 04．建立一批可跨 Task 重用的商品

除了已提交的 S01，依表建立。共用欄：Condition=USED、Location=Library、Description=`BB14 functional test item. Meet at Library.`、Second category 留空、正常照片只放 photo-1.png 一張即可。每次 Submit 確認後回 My listings；不能把不存在的「Duplicate listing」當成操作。

| 商品代號 / 完整標題 | Seller | Type | 主分類 | Price / 最大借期 | 後續用途 |
|---|---|---|---|---|---|
| S01 `BB14-S01 Calculus book #123` | S1 | SELL | Books | HK$80 | 上述 6 圖、AI、主買賣、counter、匿名評價、凍結條款 |
| S02 `BB14-S02 Zero-price notes` | S1 | SELL | Books | HK$0 | 真正零價 Sale、出價額度、拒絕、Live 編輯 |
| S03 `BB14-S03 Desk lamp` | S1 | SELL | Electronics | HK$120 | open offer、Live 重審、定向下架通知、舊畫面舉報 |
| S04 `BB14-S04 Storage box` | S1 | SELL | Household | HK$30 | open offer、Admin bulk edit、Seller bulk delete |
| S05 `BB14-S05 Sports bag` | S1 | SELL | Sports | HK$50 | open offer、Admin bulk edit、Seller bulk delete |
| R01 `BB14-R01 Reject one` | S1 | SELL | Other | HK$10 | 拒絕理由及批量拒絕，不用於交易 |
| R02 `BB14-R02 Reject two` | S1 | SELL | Other | HK$20 | 第二個批量拒絕對象 |
| X01 `BB14-X01 Other seller` | S2 | SELL | Furniture | HK$200 | 第六筆 offer、跨賣家篩選、Admin 代發及刪除 |
| L01 `BB14-L01 Manual return` | S1 | LEND | Electronics | 7 Days + 0 Hours | 借期邊界、counter、自還、負面評價 |
| L02 `BB14-L02 Offline return` | S1 | LEND | Electronics | 7 Days + 0 Hours | 五筆借用額度、全程式關閉後補跑 |
| L03 `BB14-L03 Deleted lender` | S1 | LEND | Electronics | 7 Days + 0 Hours | 額度、最後刪除 lender 但保留借用 |
| L04 `BB14-L04 Quota four` | S1 | LEND | Electronics | 7 Days + 0 Hours | 額度及釋放 |
| L05 `BB14-L05 Quota five` | S1 | LEND | Electronics | 7 Days + 0 Hours | 額度及釋放 |
| L06 `BB14-L06 Automatic return` | S1 | LEND | Electronics | 30 Days + 0 Hours | 全域上限、未接受提案過期、第六筆、5 秒自動歸還、重用徽章 |
| G01 `BB14-G01 Free mug` | S1 | GIVEAWAY | Household | 不填價格/借期 | 雙人競爭、withdraw、decline、完成、中性評價 |

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 04.01 | S1 建 S02–S05、R01、R02、G01；共用欄使用上表 | 各只有一筆 PENDING，Sale 可為 0，Giveaway 不需假價格 | T2.3、T2.5 |
| 04.02 | 建 L01 時先試 Days=0、Hours=0；Hours=-1、24；Days=-1、1.5；再試 0 Days + Hours=`0.0011111111`（約 4 秒）並提交 | 零值/負值/不合格式拒絕；4 秒小於測試模式最短 5 秒，不能提交；仍是可繼續修改的草稿，不多建商品 | T2.3、G3、TA 澄清 |
| 04.03 | 同一 L01 先試 31 Days 提交拒絕；再設 0 Days + Hours=`0.0013888889`（約 5 秒）並提交，確認成功 PENDING；My listings → Edit selected 改為表中的 7 Days + 0 Hours 並保存。之後按表建 L02–L06，L06 用 30 Days | 支援天+小時；5 秒在測試模式是有效的最大值，沒有額外 2 小時限制；30 天有效、31 天拒絕。L01–L06 最終借期按表、全部 PENDING，後續仍用 7 天 L01 測 5 秒 Buyer request | T2.3、TA 澄清 |
| 04.04 | A0 → Add listing for seller，先不選有效 seller 嘗試提交，再選 S2，按表建 X01 | 無有效 seller 不可提交；有效 X01 為 S2 所有，進普通 PENDING，不能繞過審核直接 LIVE | T3.7 |

## 05．先單獨審核 S01；其他商品留給之後批量操作

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 05.01 | B1 Marketplace 搜尋 `BB14-` | 沒有未審商品；S1 能在 My listings 看到全部自己的 PENDING | T1.3、T2.5 |
| 05.02 | A0 Review submissions 搜尋 S01，View details，逐圖看 6 圖和完整說明 | 能核對標題、Seller username/full name、分類、type、meetup、submitted date/status、所有照片和內容；沒有買家交易按鈕 | T3.2（含 H） |
| 05.03 | S01 Approve selected → Cancel，Buyer Refresh；再 Approve → 確認 | 取消仍 PENDING；確認後唯一一筆變 LIVE，Buyer 可見，S1 收批准通知 | T3.2、T1.3、T2.8 |
| 05.04 | A0 選 R01，Reject selected，理由留空確認 | 拒絕空理由，仍 PENDING；不能靠空白字元繞過 | T3.2 |
| 05.05 | Ctrl 多選 R01、R02 → Reject selected，輸入 `BB14 rejection: revise content.`，先 Cancel 最終確認，再重做確認 | 取消時兩筆均不變；確認後兩筆 REJECTED，理由保存，S1 收兩筆有理由的通知 | T3.2（H）、T2.8 |
| 05.06 | S1 My listings 看 REJECTED 理由及 PENDING-first；點表頭切換排序再重設 | 狀態完整且排序可操作；自己的 seller 名稱/帳號不重複佔欄 | T2.5、共用介面 |

## 06．用剛批准的 S01 測瀏覽、保存、聊天，不先消耗交易

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 06.01 | B1 觀察 S01 卡片、Quick preview、Open details | 標題、S1、Books、SELL、HK$80、USED、Library、posted、LIVE、封面 2、HKUST badge、未評分提示正確；細節完整 | T1.3、T1.4 |
| 06.02 | S1 View as buyer 記下 Views=v；B1 Quick preview 關閉，再由 S1 重開看 Views；接著 B1 Open details 一次再看 | Quick preview 無交易、聊天或收藏按鈕；完整詳情由頂部開啟；Quick preview、Seller 自看不加；Buyer 成功打開完整詳情增加 1 | T1.3、技術要求 view count |
| 06.03 | B1 收藏 S01；My favourites → Open details；取消收藏→Refresh→再收藏 | 保存/移除即時正確，仍指向同一商品，不建立副本 | T1.6、T1.4 |
| 06.04 | B1 在 S01 詳情勾 Follow seller；Following feed 開詳情；取消 follow、刷新，再跟隨 | 現有 S1 商品進/離 feed；保持最後為跟隨，供新商品通知測試 | T1.6、T1.4 |
| 06.05 | B1 Category bookmarks 勾 Stationery、Books；Browse bookmarked categories；取消 Books 再看 | S01 可因次分類 Stationery 被找到；儲存後重登入仍在 | T1.6（H）、T2.3（H） |
| 06.06 | B1 尚未 offer，S01 Chat 發 `BB14-PRIVATE-B1: meet at Library?` | 不需 offer 也可私聊；未建立交易或 formal request | T1.5（Chat）、UC-06 |
| 06.07 | S1 Conversations 找 B1/S01，Refresh；回 `BB14-REPLY: yes, Library.` | 雙方在同一條會話看到來回訊息；自己右、對方左；有發送人和香港時間，無 id/kind 欄 | T1.5、T2.6、共用介面 |
| 06.08 | B2 進 S01 開自己的 Chat，搜尋 `BB14-PRIVATE-B1`；A0 看可用入口 | B2 看不到 B1 私聊；Admin 沒有讀私人聊天的入口。這只證明 UI 可見隔離，不代替 API 權限證明 | G1、T1.5 |
| 06.09 | B1 再從詳情/Conversations 重開同一 S01 Chat，搜尋 `PRIVATE`、`REPLY`、不存在字串、Clear search | 仍是同一歷史，不重建會話；搜尋正確、空結果清楚、清除後恢復 | T1.5 |
| 06.10 | B1 Send 空白；再貼 message-4001.txt 發送；改貼 message-4000.txt 發送，捲到 BB14-END | 前兩次失敗且草稿不丟；4000 字元可讀到結尾、可複製，沒有省略後無法查看的內容 | T1.5、NFR |
| 06.11 | B1 登出/登入，再搜尋長訊息結尾與最初 PRIVATE | 全部保留，跨重啟/登入可搜尋 | T1.5、G5 |
| 06.12 | B1 在 Marketplace 只填 Max HK$=`100`，點 Search / refresh；再清空價格並重新搜尋 | S01（HK$80）可見、S03（HK$120）不見，LEND／GIVEAWAY 都不會被當成零價；清空後其他類型可再出現 | T1.3、UC-05 |
| 06.13 | B1 在 Marketplace 選 **Title** 搜尋 S1 的 username，再改 **Seller** 並重新搜尋；A0 在 All listings 比較 **All displayed columns** 與 **Title** 搜尋 `Books` | Title 不會比對賣家或分類；Seller 能找到 S1 的刊登；All displayed columns 能找到分類為 Books 的刊登 | T1.3、T3.7（H） |
| 06.14 | A0 在 Pending submissions 選一個目前沒有刊登的分類或類型，清空搜尋，再 Refresh | 選項仍可選並保留；表格顯示空結果。選回 All 恢復原列表 | T3.2（H） |

## 07．在 Buyer 已跟隨之後批量批准，其餘篩選一次完成

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 07.01 | A0 待審頁分別按 title=`BB14-L`、seller=`bb14_seller1`、category=Electronics 搜尋；type=LEND、submitted date=今天 | 組合僅顯示符合條件的待審；日期、type、seller 等可用 | T3.2（H） |
| 07.02 | 清空全部篩選，表格多選所有剩餘 BB14 PENDING；Approve selected 先 Cancel 再確認 | 取消不批；確認批量 LIVE，含 X01。R01/R02 維持 REJECTED，不被混批 | T3.2（H） |
| 07.03 | B1 Notification board 篩選新關注商品分類；B2 同樣查看 | B1 收到 S1 首次公開商品通知；B2 沒跟隨 S1，不會收到此類通知；X01 的 S2 不混入 B1 關注通知 | T1.6、T1.9 |
| 07.04 | B1 Marketplace 分別搜尋 `BB14-S03`、`bb14_seller1`、不存在字串 | title/seller 搜尋正確、無結果提示清楚；清空恢復 | T1.3（H） |
| 07.05 | 分別選 category=Stationery、type=LEND、condition=USED、location=Library，再做組合篩選 | 主/次類皆可被發現；每項及組合結果正確，不只改選單標籤 | T1.3（H） |
| 07.06 | Price min=30,max=80；再試 min=80,max=30、min=-1、非數字；最後清空 | 合理範圍結果正確，錯範圍有錯誤，不損資料；S02 真正 Sale 價格 0 仍會顯示 | T1.3（H） |
| 07.07 | 比較 SELL/LEND/GIVEAWAY 詳情和按鈕；逐項從 Marketplace、Favourites、Following 開啟 | 動作分別 Make offer/Borrow request/Claim giveaway；非 LEND 沒有 Maximum loan 0；圖片/標題不重複 | T1.4、T2.5（H） |
| 07.08 | W-S 暫登入 S2：My listings、Incoming requests、Statistics、Conversations；然後切回 S1 | 只有 X01 及 S2 自己資料，不出現 S1 私聊/私人請求；S2 可看自己的 buyer-style 預覽 | T2.2、T2.5、T2.6、G1 |

## 08．五筆 offer、counter、競爭與一次買賣完成

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 08.01 | B1 S01 Make offer，依次價格 `-1`、`70.001`、`abc`；再 `70`，Cancel 最終確認並關proposal。改從S01的Chat → Formal offer / counter，以70確認提交 | 無效或取消不建request；Chat入口的正式出價成功，有商品、Seller、HK$70、Library和警告，沒有內部ID/空日期 | T1.5、T2.6 |
| 08.02 | B1 對 S02、S03、S04、S05 各 offer HK$10、100、25、40 | 共五個 open sale offers；My deals & requests 可見它們 | T1.5（H）、T1.7 |
| 08.03 | B1 對 X01 offer HK$150 | 第六個被拒絕；已存在五筆不改，X01 無多出 B1 request | T1.5（H） |
| 08.04 | B2 對 S01 offer HK$72；B1 看 Recommendations | S01 歷史 request 數最多，應排在較少 request 的同批商品前；不是要求個人化/LLM 推薦 | T1.3（H） |
| 08.05 | S1 Incoming requests 搜 title/category/type/status，開 B1/S02 詳情和 Chat，再 Decline；先 Cancel、再確認 | 原價及對方資訊可查；取消不改，確認拒絕；B1 收拒絕通知，open count 釋放 | T2.6、T1.9 |
| 08.06 | B1 再對 X01 offer150；成功後 Withdraw；再 Withdraw S04、S05 | 釋放後可以再提交；Withdraw 前確認、取消不動作；最後 S01、S03 仍 open | T1.5、T1.7 |
| 08.07 | S1 對 B1/S01 Counter selected request，先試負值再填78並確認 | 無效不改；有效 COUNTERED，B1 收通知；聊天追加不可變正式78報價，不建立 Deal | T2.6、T1.5 |
| 08.08 | S1 對該 COUNTERED 按 Accept original request 並確認 | 不能接受自己的 counter；無 Deal、商品仍 LIVE | T2.6、UC-18 |
| 08.09 | B1 選 S01 counter，開 Accept seller counter 的最終確認（78）先不按 OK；S1 Conversations選S01/B1，Formal offer / counter再counter75；回B1按舊確認OK | Seller也能從Chat正式還價；舊revision被拒絕，沒有以78成交；Refresh後看到75 | T1.5、T2.6、G4 |
| 08.10 | B1 Refresh 後接受75，確認 | 一筆 BOUGHT/ACTIVE Deal；S01 SOLD，B2 競爭 request CANCELLED；各方通知清楚 | T1.5、T1.7、T2.6 |
| 08.11 | B2 用舊詳情再 Make offer/接受舊 request；S1 對已接受 request 再 Accept 或 Decline | 失效操作拒絕，不能多一筆 Deal，也不能放回 LIVE | T1.5、T2.6、G4 |
| 08.12 | S1 嘗試編輯/刪除 SOLD S01；B1 看 grey/red availability、重開 My deals 的 Listing 和 Chat | Seller 不可改/刪 occupied；Buyer 不能新交易，但歷史及舊70/78/75報價仍可讀 | T2.5、T1.3、T1.7 |
| 08.13 | B1 在未完成的 S01 點 Rate seller，嘗試提交評價 | 在完成前不可存評價；回到 Accepted deals | T1.11 |
| 08.14 | B1 Complete / self-return → Cancel，再確認收到 S01；自動 rating 視窗暫關，保留待11章統一評價 | Cancel 不改；確認後 COMPLETED，Seller 收完成通知；歷史增加一筆，可稍後 Rate seller | T1.7、T1.10、T2.8 |
| 08.15 | S1 編輯 LIVE S03 的 description，加 `BB14 edited.` → Save changes | 轉 PENDING，Buyer 不能新交易；原 B1 open request 取消，不能用舊畫面完成交易 | T2.5、G4 |
| 08.16 | A0 重新批准 S03；B1 對 S03 再 offer100；查關注通知 | 重新公開但不重複「第一次發布」的 follower 通知；新 request 正常，留給13章下架 | T2.5、T3.2、T1.6、T1.9 |

## 09．只用 G01 測競爭、兩種釋放和完成

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 09.01 | B1/B2 各先開同一個 LIVE G01 的 Claim giveaway 最終確認；兩人最好同時操作，單人則先 B1 OK、立刻 B2 OK | 只一個成功、G01 立即 RESERVED；另一人失敗且不留有效重複 Claim | T1.5、G4 並發 |
| 09.02 | 勝者（本輪安排 B1）在 Seller 尚未接受前 Withdraw | 釋放自己的 reservation，G01 回 LIVE，沒有 Deal | T1.5、T2.6 |
| 09.03 | B2 再 Claim；S1 嘗試 Counter 該 Claim | Claim 沒有合法 counter；被拒絕，不改 request | T2.6 |
| 09.04 | S1 Decline B2 Claim，確認 | Claim declined，G01 回 LIVE；B2 收通知 | T2.6、T1.9 |
| 09.05 | 再做兩人競爭，這次安排 B2 先成功；S1 Accept original request | 唯一 RECEIVED/ACTIVE Deal，G01 GIVEN；其他人不能再領 | T1.5、T2.6 |
| 09.06 | B2 對已接受 Claim 嘗試 Withdraw，S1 對該 Claim 再 Decline | 不能撤銷已有 Deal，不能回 LIVE | T1.7、T2.6、G4 |
| 09.07 | B2 Complete / self-return 確認收貨；rating 視窗暫關 | RECEIVED/COMPLETED，進 B2 history；Seller 收完成通知；待11章中性評價 | T1.7、T1.10、T2.8 |

如果競爭勝者與安排相反，先按09.02釋放，再讓目標使用者成功；不要新建商品或改資料庫。單人先後確認只能證明舊可用畫面被拒絕；真正同時競爭最好由兩人操作，記錄測試方式。

## 10．六個 LEND 重用：日期邊界 → 五筆額度 → 自還 → 離線回收

### 10A．日期邊界先測完，才建立需要計時的 Deal

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 10.01 | B1 L01 Borrow request，先看提示，再把 Start 改成未來另一時間 | 顯示最短5秒、該商品最大7天；有 Days/Hours/Minutes/Seconds 和不可編輯的計算 end；Latest end 隨 Start 改為 start+7天，不只泛寫30天 | T1.5（H）、T2.3 |
| 10.25 | 同一未提交表單填 Days=1、Hours=2、Minutes=3、Seconds=4，核對 end；Start 再加10分鐘；依次試 Hours=24、Minutes=60、Seconds=60、Days=-1、Days=1.5、Seconds=abc，最後 Cancel | 有效借期精確為93784秒，end=start+1天2小時3分4秒，Start 加10分鐘則 end 同加10分鐘。end 不能手改；負值/小數/非數字/超範圍被阻止或確認時拒絕，不建 request。此新增 ID 保留舊引用，請在這裡執行 | T1.5、T2.6、NFR |
| 10.02 | 重新開 Borrow request；Start 分別填不存在日期 `2026-02-30 12:00:00`、錯格式、`24:00:00`，借期 Seconds=5；每次 Confirm proposal | 拒絕不存在/無效時間，不自動變成下一個月，不建 request；無效 Start 不顯示誤導的有效 end | T1.5 |
| 10.03 | 使用合法 Start，逐次試 Start 在過去且 Seconds=5；再用未來 Start、借期四欄全0；最後試負數借期 | 全部拒絕，資料不變；不能用零／負借期製造 end<=start，end 不可手動倒填 | T1.5 |
| 10.04 | future Start=N+5分鐘；先設 Seconds=4；再設 Days=7、Seconds=1（其餘0） | 拒絕過短及超過商品7天上限；未建立 request | T1.5（H） |
| 10.05 | 同一 L01，Days/Hours/Minutes=0、Seconds=5；核對 end=start+5秒，Cancel 最終確認，再確認；接著再提交同商品第二筆 open request | 取消不存；5秒有效，確認和保存後的日期／借期一致；重複 open request 被拒絕；Withdraw 該有效 request 供重用 | T1.5、G3/G4 |
| 10.06 | L06（max30天）試 Days=30、Seconds=1（其餘0），之後改Seconds=0 | 超過拒絕；30天整可提交 pending，然後 Withdraw。這不需等待30天 | T1.5（H） |
| 10.07 | 另開一個指定同 DB、`-Dmarketplace.testMode=false` 的視窗登入 B1；L01 逐試 Seconds=5；Hours=1、Minutes=59、Seconds=59；Hours=2、Minutes/Seconds=0 | 前兩者（5／7199秒）拒絕，7200秒（2小時）可 pending；Withdraw 後關正常模式視窗。此模式 Seller 最大值也須涵蓋7200秒，不會重寫舊測試資料；所有其他流程仍用 testMode=true | T1.5（H）、G3 |
| 10.08 | B1 L06 提出 Start=N+30秒、Minutes=1（其餘0）的 pending；趁等待，A0 開 All deals 看既有 Sale/Giveaway。到 start+5秒、**尚未到計算出的 end** 時 S1 才 Accept | 最終接受因開始時間已過而拒絕，沒有借用 Deal；未到 end 仍是 PENDING，不能提早 auto reject。立即由 B1 Withdraw 供下一步重用；若已超過 end，記錄計時失誤、重做此列 | T1.5、T2.6、G3 |

正常模式命令：

```powershell
.\mvnw.cmd '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=false' javafx:run
```

### 10A 續．先用 L06 驗證未接受提案的 auto reject

以下新增 ID **10.21–10.24** 保留原先 10.09–10.20 的引用；請在這裡執行完，才往 10B 做配額測試。每次使用同一個 LIVE L06 和新的 `N`，不建立新帳號／商品；全部先不接受，故不增加 ACTIVE 或完成 Deal。每個等待時段可整理已保存的聊天／AI／審核截圖。

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 10.21 | B1 L06 提出 Start=N+30秒、Seconds=5（其餘0），保留 PENDING；A0 或其他 UI 保持運作。到計算出的 end+5秒，B1/S1 Refresh；開原 Chat／搜尋提案，再反覆 Refresh | 自動 REJECTED，Buyer/Seller 各有一次可讀的「借用提案已過期」原因／通知；原請求及提案訊息保留，L06 仍 LIVE、沒有 Deal。舊 Accept/Counter/Withdraw 不可把它復活，也不重複通知 | T1.5、T1.7、T1.9、T2.6、T2.8、G4/G5 |
| 10.22 | B1 重用 L06 提出 Start=N+5分鐘、Minutes=5（其餘0）；S1 立即 Counter 成新 Start=當下N+30秒、Seconds=5（其餘0），B1 不接受。到**最新 counter 的計算 end+5秒**，兩方 Refresh，查看聊天中的兩版日期及通知 | COUNTERED 自動變 REJECTED，以最新 end 判斷；原提案／counter 兩版仍可搜尋、雙方各收一次原因；不等原提案的較晚結束，也不產生 Deal | T1.5、T1.9、T2.6、T2.8、G4/G5 |
| 10.23 | B1 再用 L06 提出 Start=N+30秒、Seconds=5（其餘0）；S1 在原 start 前立即 Counter 成新 Start=當下N+2分鐘、Minutes=1（其餘0）。等**原 end+5秒、最新 start 之前** Refresh，最後 B1 Withdraw／decline counter | 較舊快照已過期不會拒絕目前仍未到 end 的 COUNTERED；顯示最新日期，原快照保留。Withdraw 後可重用 L06；若錯過新 start 只核對最新 end，不能把過開始的 Accept 算成功 | T1.5、T2.6、G4 |
| 10.24 | B1 L06 提出 Start=N+30秒、Seconds=5（其餘0），不接受；確認沒有獨立 worker，立即關閉**全部測試 DB 的 UI**。到計算出的 end+10秒，以00章命令重開 W-A/W-S/W-B1/W-B2，再 Refresh／重啟一次 | 啟動 catch-up 將原 PENDING 變 REJECTED；雙方各一次過期通知，歷史／原日期保留，L06 仍 LIVE、無 Deal。重啟／Refresh 不重複；全停期間不能要求程式運作。18章前重用此商品仍合法 | T1.5、T1.9、T2.6、T2.8、持久化、G4/G5 |

這四列測的是**未接受提案**的拒絕；10C 測的已接受借用仍應 RETURNED，不能混用 REJECTED。SELL/GIVEAWAY 及已經完成／撤回／拒絕的請求不應被這個 LEND 規則更改。10.24 關窗前若操作不及而已到 end，應重做該列，不能把已在線拒絕的結果當成離線 catch-up。

### 10B．先有第六筆 pending，再讓第五筆變 ACTIVE

每次都用**新的 N**，提出後立即切 S1 接受，避免手動操作太慢。L01 用較長的45分鐘終點，先留出額度測試時間；L02–L05 不需要真的借兩小時。

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 10.09 | B1 L01：Start=N+3分鐘、Minutes=45（其餘0）；S1 Counter 表單應預填原 start 和0/0/45/0借期，先試 Days=8及負借期拒絕，最後改 Start=當下N+2分鐘、Minutes=45（其餘0）；B1 接受最新 counter | Counter 同樣用 Start+借期，計算 end=start+45分鐘且不可手改；建立 BORROWED/ACTIVE、商品先 RESERVED，開始後 LENT。接受後的 start/end 必須等於確認提案，不得把45分鐘從接受當下重新起算 | T1.5、T2.6 |
| 10.10 | B1 先對 L06 提出 Start=N+20分鐘、Hours=2（其餘0），保持 pending，不接受 | 這時只1個 ACTIVE 借用；pending 本身不占 ACTIVE 五筆 | T1.5（H） |
| 10.11 | 對 L02、L03、L04、L05 依次各提出 Start=各次N+2分鐘、Hours=2（其餘0），S1 每筆立即接受；A0 All deals 篩 type=BORROWED、status=ACTIVE | L01–L05 共5個 ACTIVE Deal，資料沒有串商品；未到開始者可為 RESERVED；Admin的ACTIVE篩選確實顯示這5筆 | T1.5（H）、T2.6、T3.5 |
| 10.12 | S1 接受10.10保留的 L06 pending | 最終 quota 檢查拒絕，不產生第6個 ACTIVE Deal | T1.5（H）、T2.6 |
| 10.13 | B1 Withdraw L06 pending，再對 L06 提出新的合法 borrow | 現有5個 ACTIVE 時提交也拒絕；不只在接受時才檢查 | T1.5（H） |
| 10.14 | L01 開始後，B1 My deals → Listing/Chat 檢查 due；Complete / self-return 先 Cancel、再確認；rating 暫關 | 開始後顯示 LENT；取消保持；確認為 RETURNED、L01 LIVE、歷史增加、名額釋放；保留後面負面評價資格 | T1.7、T1.10、T2.5、T2.8 |

如果10.14時尚未到 L01 start，先做12.01的 Sale/Giveaway 歷史檢查或14章的通知操作，再回來。不要用「未開始就自還」代替這個正常已借出案例。

### 10C．Buyer 離線但有其他視窗運作；全程式關閉後補跑

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 10.15 | 空出名額後 B1 L06：Start=N+60秒、Seconds=5（其餘0），核對計算 end後由S1立即接受；B1 登出，A0/S1 視窗保持開啟 | 精確5秒借用可被接受，保存計算出的日期而非接受時重算；不要求賣家最大借期也設5秒 | T1.5、T2.6 |
| 10.16 | 等到end後約5–10秒再讓 B1 登入；期間可檢查 A0 的 Sale/Giveaway 紀錄、篩選與匯出 | B1 離線仍有一筆到期提醒及自動 RETURNED；L06 回 LIVE；原 agreed start/end 不變，不重複回收 | T1.7（H）、T1.9、T2.8 |
| 10.17 | L02 開始後 B1 自還既有長借用；再用 L02 提出 Start=N+60秒、Seconds=5（其餘0），S1 立即接受 | 同商品可在前筆歸還後重借，形成另一個 Deal，不覆寫舊 history | T1.7、T1.10 |
| 10.18 | 確認沒有 standalone worker，**關閉所有測試 DB 的 UI 視窗**；到end後再多等10秒；等待期間檢查先前匯出的檔案，不做新的 UI 操作 | 所有程序停止時不要求程式憑空執行；這是離線補跑前置 | G5 |
| 10.19 | 用00章同 DB 命令重開 W-A、W-S、W-B1、W-B2；查看 L02、提醒、原日期；再重啟一次或反覆 Refresh | catch-up 後 RETURNED、日期保留、提醒/Deal 不重複；資料跨重啟保留 | T1.7、T1.9、T2.8、G4/G5 |
| 10.20 | L03/L04/L05 開始後在 B1 依次 self-return 長借用，暫關新 rating 表單 | 全部回 LIVE、quota 釋放，留給後面重用；不需等待原本2小時 | T1.7、T2.5 |

**Overdue 紅色觀察（T3.5 H）**：接 10.16，A0 在 **All deals** 清除舊的 `ACTIVE` 篩選，改選 `Type=BORROWED`、`Status=RETURNED`、`Overdue=OVERDUE`。L06 應仍標紅，**Seller receipt confirmed** 顯示 **Awaiting seller**，Listing 已回 LIVE。S1 在 **Incoming requests & deals** 的 **Accepted deals** 選該筆 L06，按 **Confirm item received** 先 Cancel，再確認。A0 Refresh：該筆從 overdue 結果移除；清除 overdue 篩選後，仍為 RETURNED，原截止及完成時間不變，並可看到賣家確認時間。可接 10.19 用 L02 重複一次，核對離線補跑也會保留待確認狀態。

如要額外驗證「所有 UI 關閉但獨立 worker 保持開啟」，使用附錄 A，同樣重用 L06，不新建商品。

## 11．三筆完成 Deal 產生三種評價，並完成剩餘三次 LLM

先不要 hide 評價，否則會妨礙三種 sentiment 和平均值檢查。

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 11.01 | B1 S01 Rate seller：確認Stars只允許1–5且不能輸入0/6，選5，先空 review 提交；再填 `Seller arrived on time. The book matched the description. Very helpful.`，勾匿名提交 | 越界星數不能選；空白拒絕；有效存一筆5星匿名評價，S1 收新評價通知 | T1.11、T2.8 |
| 11.02 | B1 對同一 S01 再 Rate seller 提交；B2 嘗試對自己的非S01交易當成S01評價 | 同一Deal不可重評；B2沒有S01 completed Deal可用作評價。只觀察UI隔離，不硬改ID | T1.11、G1 |
| 11.03 | B2 G01：3 stars，`Collected the mug at Library. It is a white mug.`，不匿名 | 存一筆中性內容；S1看到B2 username而非Anonymous | T1.11 |
| 11.04 | B1 L01：1 star，`The seller was late and the item did not work. I had a bad experience.`，不匿名 | 第三筆評價成功；最近排序以此在前；S1當下平均=(5+3+1)/3=3.00 | T1.11、T2.10 |
| 11.05 | B2 從 S1 的商品詳情開 **Seller reviews**，在 S01 的匿名 5 星評價按 **Mark helpful**；再找自己的 G01 評價 | 第一筆有用票只 +1，按鈕變 **Marked helpful** 且不可再按；自己的評價不能投票 | T1.11（H） |
| 11.06 | 在 **Seller reviews** 把 **Sort reviews by** 由 **Most recent** 切到 **Most helpful** 再切回；S1、B2看S01作者，A0 用 **Read full review** 核對 Buyer、Seller 和 Deal context | 最近優先時新評價在前；最有用時已投票的 5 星評價在前。普通角色只見 Anonymous，Admin 可追溯 B1 和交易 | T1.11（H）、T3.8、UC-26 |
| 11.07 | B1 看 S1 其他LIVE商品的卡片/詳情及 Seller reviews | 平均3.00、三筆可見評價、verified badge一致；不是只在一個頁面更新 | T1.3、T1.4、T1.11 |
| 11.08 | S1 Reviews & feedback 選匿名5星，選一個 reply template，改成 `Thank you! See you at Library again.` 並送出；B1看通知 | 模板可編輯，公開回覆正確；雖匿名仍送到真正B1，不是送B2 | T2.10、T1.9 |
| 11.09 | S1 對5星正向內容 Analyze selected review with AI，等結果；依序對3星中性、1星負面各一次 | **LLM 第4、5、6次**；結果應為positive/neutral/negative，合理對應內容，存後重開仍在；失敗保留原label，不自動重試 | T2.10（H） |
| 11.10 | S1 Feedback analytics，查看rating和sentiment圖，再離開重進 | 三星級各1；若分類成功且語義正確，三種sentiment各1。缺服務為BLOCKED，不把Unavailable算已分類 | T2.10（H） |
| 11.11 | S1 Flag review 選1星負評，空原因先拒絕，再 `BB14 moderation test: inspect review.`；A0 Reports Inspect target | 建PENDING report且Admin能看完整評價/回覆/作者；報告本身不自動hide | T2.10、T3.6、UC-25 |
| 11.12 | A0 Uphold & remove / hide target；resolution留空拒絕，修正 `BB14 upheld review report.` 確認；再嘗試處理同一 report | 隱藏1星，不重複處理；S1不能自行hide。普通角色平均變4.00，Admin仍有歷史 | T3.8、T2.10、UC-25 |
| 11.13 | B1 先保持 **Seller reviews** 開啟；A0 **Seller ratings** 依 Buyer 欄搜尋 `bb14_buyer1`，再清空搜尋；按 Seller、Score=3、日期篩選後**重新選擇** B2 給 G01 的 3 星評價。點 **Hide selected review** 先留空，再填 `BB14 direct moderation test.`，確認框核對商品、參與者、星數和正文後才按 OK | 空理由不會隱藏任何評價；只有選中的 3 星變為 Hidden=Yes。切回 B1、S1 視窗或按 Refresh，雙方都只見公開 5 星，平均 5.00；Admin 仍可查被隱藏的原紀錄 | T3.8、T1.11、UC-26 |

LLM 總預算到這裡最多6次。若語義錯或產生幻覺，留下原始回覆/截圖並記FAIL；不反覆請求直到「抽到正確答案」。

## 12．重用完成紀錄測歷史、統計、匯出和徽章

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 12.01 | B1 My deals & requests、Deal history & insights；B2同樣查看 | 每個人只見自己的Deal；history只含COMPLETED/RETURNED，不含失敗、withdraw或仍ACTIVE；至少有Bought/Borrowed/Received三型分布於兩Buyer | T1.7、T1.10、G1 |
| 12.02 | B1 依title、category、seller、status/type搜尋/篩選，再設From=今天、To=今天；改明天、再只填From/只填To | 組合、空結果、全日inclusive和單邊範圍正確；清空恢復 | T1.7（H）、T1.10 |
| 12.03 | 從history再開S01 Listing/Chat及歸還L01 | 成交/歸還後仍可讀詳情與歷史；不能再次新交易SOLD物品 | T1.7、T1.10 |
| 12.04 | B1先不設篩選 Export current results → CSV及PDF各一次，檔名含 `BB14-history-all`；一次Save dialog Cancel | Cancel不產生檔；成功檔可開，列數、使用者、類型、日期、結果正確；沒有內部ID、null - null或空Search片段 | T1.10（H） |
| 12.05 | B1只篩到L01，再匯出CSV/PDF `BB14-history-filtered` | 只含畫面符合的紀錄；其他Buyer、其他商品不混入，標題反映實際條件 | T1.10（H） |
| 12.06 | 匯出視窗另選不能寫入的目的地或已不存在的資料夾（若OS選檔器允許）；取消/失敗後再存有效路徑 | 有可理解錯誤，程式可繼續，先前成功檔不被毀；未允許的情況記OS已阻止 | T1.10、錯誤處理 |
| 12.07 | Insights for current filters，先所有資料再單類別 | 月份/類別圖與當前篩選數量一致，不是固定假圖；首筆完成有milestone badge | T1.10（H） |
| 12.08 | S1 Statistics，From/To選含本輪日期，依次Weekly/Monthly，Apply & save dashboard；記Views總數V，B1再Open details L04一次後重查 | 累計Views由V+1，不把06.02一次增量誤當全部瀏覽；Requests/Completed對應本輪行為，平均只計公開評價；圖只與它標示的對應metric核對，不把星數加進交易數 | T2.9（H） |
| 12.09 | 同頁取消一個metric，Apply & save dashboard；離開重進、S1登出/登入 | 選擇保留，圖/表只顯所選；日期反向或空必要日期時提示，不清掉原資料 | T2.9（H） |
| 12.10 | 選一個明確From/To及Weekly，匯出PDF/XLSX；再改不含今天的日期範圍匯出 | 欄名/表格/實際期別一致，Stats標題取外層日期，不是null；空範圍正常顯示無資料/0/N/A | T2.9（H） |
| 12.11 | A0 All deals，按title/buyer/seller/type、COMPLETED/RETURNED、日期和overdue控件檢查；匯出CSV/XLSX。ACTIVE已在10.11有資料時驗證 | 管理員可看到兩個Buyer三種Deal；日期與交易不可串，匯出為當前篩選且Excel可開。此時沒有ACTIVE就不要求選單憑空有該值 | T3.5（H） |
| 12.12 | 開CSV、XLSX和PDF人工對照至少一筆名稱、價格、日期、中文/長文字 | 中文無亂碼，PDF無截斷/超邊界；PDF圖像文字不可選是已記錄限制，字形錯則記FAIL/環境問題，不用換行測試掩蓋 | T1.10、T2.9、T3.5、NFR |

### 可選深度：10/25筆徽章，不重新建立帳號/商品

讀取B1當前完成數 `C`，反覆重用 LIVE L06：每次 Start=新N+30秒、Seconds=5（其餘0），S1立即接受，等自動歸還；不要重送同一已完成request。做 `max(0,10−C)` 輪到10，再查10筆badge；25門檻同理。等待時做14章通知/16章profile。1筆、10筆、25筆是本專案門檻；題目要求milestone機制，核心12.07驗證它存在，若要驗證所有實作門檻再執行本節。不得把未執行的25筆門檻標PASS。

## 13．Admin 任意狀態管理、歷史條款、定向移除與舉報

先做不破壞商品的操作，再下架。S04/S05留給15章Seller bulk delete，不要提早永久刪掉。

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 13.01 | A0 All listings 用seller=S1/S2、category、status=SOLD/LIVE/REJECTED篩選，清空後找S01 | 可管理各狀態、篩選正確，不僅待審 | T3.7（H） |
| 13.02 | Admin編輯已SOLD的S01價格為99、描述加 `BB14 admin edit.`；記錄後檢查B1 Deal及聊天 | Listing可由Admin改；成交金額仍75、舊70/78/75訊息不變；不能改凍結的Seller/type/Deal條款 | T3.7、G4 |
| 13.03 | A0多選S04/S05 → Bulk change location=`Atrium`，先Cancel再確認；Version history選紀錄 → View selected changes | Cancel不改；確認兩筆位置更新；表格為Date／Changed by／Changes，完整視窗有Before／After、可複製、操作者及時間，沒有原始JSON或Base64。不要刪版本來測 | T3.7（H） |
| 13.04 | B1在My deals開SOLD S01、B2開GIVEN G01，Report listing先空理由、再各填 `BB14 completed-item issue.` | 空理由拒絕；公開SOLD/GIVEN仍可報，生成PENDING report，不自動下架。沒有題目未規定的任意截止天數 | T1.4、UC-14 |
| 13.05 | A0 Reports逐筆Inspect target；Dismiss report先Cancel、再以 `BB14 dismissed after inspection.`確認 | 取消保留；確認有resolution，商品保持SOLD/GIVEN；真正reporter收到可讀結果 | T3.6、UC-25 |
| 13.06 | B1收藏S03並保留open offer；B2僅在S03聊天，不offer。記錄兩人的S03移除通知數 | 建立「有active offer」和「chat-only」對照；避免只比較總未讀數 | T1.9 |
| 13.07 | B1在仍LIVE S03先提交並確認一筆舉報 `BB14 report before takedown`；再開第二筆 `BB14 stale target`，把最終確認框保持開啟。A0在 **All listings** 按 **Take down**，空理由先拒絕，再用 `BB14-S03 takedown test.` 確認 | 原商品REMOVED，Seller收到原因；只有相關open offer Buyer收到下架通知，B2無此類通知；open request取消。已提交的首筆舉報留給 13.13 | T3.7、T1.9、T2.8 |
| 13.08 | 回B1按舊Report最終OK，再Refresh favourites/detail嘗試Report或Make offer | 舊畫面仍被API拒絕，不增加report；目前Report/交易disabled；收藏歷史仍能讀、可取消收藏，不能繞過移除 | T1.4、T1.6、G1、UC-14 A2 |
| 13.09 | S1看已REMOVED S03，Buyer歷史/聊天，A0再查看該record | 管理、歷史追溯保留；不能因沒有可交易性就物理毀掉歷史 | T2.5、T3.7、G5 |
| 13.10 | B1在仍公開X01提交report=`BB14 listing report test.`；A0 Reports Inspect target，Uphold並填resolution=`BB14 upheld listing report.`，先Cancel最終確認 | 提交report不自動移除；Admin可查商品/Seller/內容；取消處理時仍PENDING且商品LIVE | T1.4、T3.6、UC-25 |
| 13.11 | A0對X01同report再次Uphold並確認，再嘗試重複resolve並Inspect target | report為REVIEWED、X01被移除，B1收結果、S2收移除原因；不能重複處理；被移除目標歷史仍可查、不復活 | T3.7、T3.6、UC-25 |
| 13.12 | A0對已REMOVED的X01做Delete selected（先Cancel，再確認）；S2重新登入My listings/通知 | Cancel不刪；確認軟刪除且Buyer不可新交易；舊管理版本與已存在請求/聊天可追溯 | T3.7（H）、T3.3歷史規則 |
| 13.13 | A0 開 **Reports**，選 13.07 的 `BB14 report before takedown`，按 **Inspect target** 核對 S03 的下架理由，再用 **Record as reviewed** 填 `Already taken down; no further action.` | 舉報仍可查；處理前 Status=PENDING、Target status=REMOVED，**Uphold & remove / hide target** 不可按。確認後舉報為 REVIEWED，原下架理由及版本不變，賣家不會再收到下架通知 | T3.7、UC-25 A3 |

## 14．用同一套步驟檢查三個角色通知及共同介面

本節對 B1、S1、A0 各做一次；B2只需核對收件人隔離。已有資料包含offer/counter/decline/complete、chat、borrow reminder、跟隨、approve/reject、report及account update，無須為通知再創造交易。

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 14.01 | 每個角色開Notification board，核對分類、時間、Message 及 badge；列表無 Context 欄，按 Read / view 才看到詳細背景 | 內容完整可讀，沒有系統會話/Deal/request編號、ref id欄；Urgent/Read為Yes/No；真正商品名#123保留 | T1.9、T2.8、T3.6 |
| 14.02 | 用S03下架/借用提醒等urgent與一般通知比較順序、反白；改category/urgent/日期/搜尋；再開啟 Show archived，選一個目前沒有記錄的類別 | Urgent在前；篩選和日期有效；適用於該角色的分類及 Yes/No 仍可選，沒有符合的記錄時顯示空結果 | T1.9（H）、T2.8（H）、T3.6（H） |
| 14.03 | 記badge U，選一筆未讀 Read/view，再Mark selected read同一筆 | 未讀減1且不重複減；其他角色badge不被錯改；輪詢更新容許數秒 | T1.9、T2.8、T3.6 |
| 14.04 | Archive selected；主列表消失，Show archived後找到；Restore | 分類/內容/時間保留；restore回主列表，沒有生成另一筆新通知 | T1.9、T2.8、T3.6 |
| 14.05 | 選一筆非關鍵通知Delete，先Cancel再確認，重登入 | Cancel仍在；確認後主/archived都不再顯示。不要刪掉尚未截圖的關鍵證據 | T1.9、T2.8、T3.6 |
| 14.06 | B2查看自己的通知，搜尋B1私聊token和B1專屬借用商品提醒；A0查三類系統通知 | B2不能看到B1通知；A0有新提交/舉報/帳號變更記錄，非只顯示一種 | G1、T3.6 |
| 14.07 | 三角色依次切兩三個頁面、開/關Create listing等臨時窗 | 現在頁面有唯一高亮；臨時窗不亂改背後選中頁；共用聊天/通知/profile風格及操作一致 | NFR |
| 14.08 | 對一條長聊天/長提示捲到BB14-END、選取複製、調整窗大小，取消一個確認 | 全文可達，不是不可展開的...；Cancel保持原資料；日期日曆月份/星期為英文 | NFR、T1.5 |
| 14.09 | 在 Notification board 選一列，按 Shift 選取相隔幾行的另一列；再移開焦點或取消選取 | 範圍選取正確；取消選取後每列訊息仍可讀，不用點該列才恢復 | NFR、T1.9、T2.8、T3.6 |

## 15．Seller 批量刪除，混合不可刪的已成交項目

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 15.01 | S1 My listings多選S04、S05、S01（SOLD），Delete selected，輸入 `BB14 seller bulk delete.`，最終Cancel | 三筆都不變，未確認操作不落庫 | T2.5（H）、G4 |
| 15.02 | 同選擇再次確認刪除 | S04/S05 eligible刪除；S01保留，結果明確報告skipped/理由，不能整批靜默刪掉occupied | T2.5（H） |
| 15.03 | S1看R01/R02的REJECTED及被移除S03，先View details，再View as buyer | Details 顯示實際狀態/原因和歷史；買家預覽另行標明核准後外觀，不會真的把Rejected改為Live或自行批准 | T2.5（H） |
| 15.04 | S2登入My listings，搜尋S01、S04；嘗試從可見操作管理S1商品 | 不出現可編輯的S1私人商品；UI無跨Owner入口。API級結論仍見19章邊界 | T2.5、G1 |
| 15.05 | 15.03查看完REJECTED後，A0 All listings多選R01/R02，Delete selected先Cancel，再以 `BB14 admin bulk cleanup.`確認 | Cancel兩筆不變；確認後兩筆一起軟刪除，Admin的批量刪除及歷史仍可追溯；不另建一次性商品 | T3.7（H） |

## 16．Profile、密碼強度、重認證、跨視窗登出

這一章之後記住密碼改變：B1、S1、A1 最後改為 **`CampusNext!2026`**；B2 邊界流程最後為 password-128.txt。A0不改密碼，保留救援登入。

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 16.01 | B1 Manage profile改Full name=`BB14 Buyer One Updated`、Residence=`Hall I`；current password空/錯、姓名空分別Save | 全拒絕，不部分保存；新姓名可見不等於已落庫，要重開核對 | T1.8（H） |
| 16.02 | B1選photo-1.png作頭像，試fake-image及>5MiB檔，current password用有效值保存；重登入，再Remove picture並保存 | 有效頭像保存/移除，無效拒絕，不清掉既有資料；驗證current password | T1.8（optional H） |
| 16.03 | S1 profile改name=`BB14 Seller One Updated`、Bio=`BB14 updated seller bio.`、locations=`Library, Atrium`，錯current拒絕再正確保存；有效/壞avatar也測一次 | 表單沒有 Residence；Seller資料及照片重開保留；Buyer看到新Seller名字/bio，無跨帳號污染 | T2.7（H）、UC-02 |
| 16.04 | W-B2暫以B1登入形成第二session；W-B1 profile依次試弱新密碼、confirm不同，最後 `CampusNext!2026` 並有效current | 強度meter隨輸入更新；錯誤不改密碼；成功後本視窗回登入 | T1.8（H） |
| 16.05 | 第二個B1視窗Refresh/開受保護頁；再用舊/新密碼登入 | 另一session也失效；舊密碼失敗，新密碼成功；W-B2重新登入B2 | T1.8（H）、G1 |
| 16.06 | S1同樣開兩session，用有效current改為 `CampusNext!2026`，核對舊/新密碼及第二窗；之後多餘窗關掉 | Seller同樣全session撤銷，商品/歷史不丟 | T2.7（H） |
| 16.07 | W-A與暫用W-B2同時登入A1；W-A Manage profile改name=`BB14 Admin Updated`，選photo-2.jpg並試fake-image拒絕；錯current、弱密碼、confirm不同各測；有效後改新密碼CampusNext!2026 | 表單沒有 Residence、Bio 或 meet-up locations；有效頭像保存、壞圖不取代；改密碼後兩個session失效，舊密碼不行、新密碼可用。W-A回A0、W-B2回B2 | T3.4（H）、UC-02 |
| 16.08 | B2 profile新密碼=`Aa1!xxxxxxxx`（12字元），有效current保存並重新登入；再改為password-128.txt內容 | 12與128兩個實際保存邊界成功，舊密碼失效 | T1.8、密碼規則 |
| 16.09 | B2嘗試改成password-129.txt，用目前128字元作current；拒絕後重登入 | 129拒絕且128仍可用，沒有部分改密碼。後續B2用128字元 | T1.8 |

## 17．AI 的零真實請求失敗路徑

不要在這裡改動有效 `config.properties`、貼出密鑰或使用假key向真服務亂打請求。使用**兩個全新 PowerShell 的程序環境覆寫**；仍使用測試 DB。S1 密碼此時是CampusNext!2026。

```powershell
# 情境A：空白覆寫model，配置驗證在發HTTP前拒絕。
$env:LLM_MODEL = ' '
.\mvnw.cmd '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=true' javafx:run
```

```powershell
# 情境B：不允許的明文HTTP位址，在網路請求前拒絕。
$env:LLM_BASE_URL = 'http://127.0.0.1:9/v1'
.\mvnw.cmd '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=true' javafx:run
```

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 17.01 | 情境A登入S1；新listing title=`BB14-D01 AI failure draft`、description=`BB14 keep this draft.`，Generate；保存/關編輯器後在Reviews選一筆Analyze，測完關情境A視窗 | 兩個入口可理解地說未設定，原draft/label保留；不是新增一次付費呼叫；保留D01給B重用 | T2.4、T2.10 |
| 17.02 | 情境B登入S1，My listings → Edit selected重開D01，Generate；再手動加 `Edited manually.`，等auto-save後關閉/重開 | 拒絕不安全位址、沒有嘗試連線；不洩漏key/JSONpath，手動草稿仍可保存。不再建立第二個失敗用商品 | T2.4、錯誤處理 |
| 17.03 | 關閉A/B視窗和兩個PowerShell；主W-S使用原環境 | 覆寫不影響正常配置；不用第7次真實呼叫證明恢復 | T2.4、T2.10 |

只有當原本其他配置有效，情境B才可單獨驗證「不安全位址」；若key/model也缺，記錄較早的配置拒絕，不能把它算成已測endpoint驗證。真實HTTP429/timeout/畸形供應商回覆本流程不主動浪費配額製造，見19章補充驗證。

## 18．最後才停用、恢復、刪除帳號及借出中的Seller

先保存截圖/匯出和三種AI分類證據。請勿停用/刪除唯一A0。

| ID | 操作 / 輸入 | 預期結果 | 對應 |
|---|---|---|---|
| 18.01 | A0選B2、S2，多選Deactivate，先Cancel再確認；他們原視窗嘗試Refresh/再次登入 | Cancel不變；確認後session失效、不能登入；只有被選帳號受影響 | T3.3（H）、T1.2、T2.2 |
| 18.02 | A0 Reactivate兩帳號，使用目前有效密碼登入 | 恢復登入；G01已完成歷史/原帳號資料仍保留，不另建帳號 | T3.3、G5 |
| 18.03 | A0對A1 Deactivate→普通Admin舊session失效；Reactivate→新密碼登入成功 | 多Admin管理的同樣狀態規則有效 | T3.3（H）、T3.1 |
| 18.04 | A1嘗試新增Admin/編輯或停用A0；A0嘗試Manage users刪自己或新增SUPER_ADMIN類型 | 普通Admin越級拒絕；自我管理/頂層刪除和升級入口受限；A0仍可用 | T3.3（H）、UC-23 |
| 18.05 | A1可新增/修改一個既有Buyer的合法姓名（用B2，不再建新帳號）；切A0查Activity log及各帳號last login/listing/deal數 | 普通Admin仍能管理Buyer/Seller；紀錄有操作者、動作、對象和時間，數量隨操作變化 | T3.3（H） |
| 18.06 | A0 Delete B2、S2；先Cancel確認它們仍可用，再確認；嘗試Reactivate和舊密碼登入 | 取消不刪；確認永久軟刪除，不可Reactivate/登入。Admin還能查原G01 Deal，不物理消失 | T3.3（H）、G5 |
| 18.07 | A0 Delete A1（不刪A0），再嘗試A1登入；查帳號變更通知/審計 | A1失效且不可恢復，A0仍能管理系統 | T3.3（H）、T3.6 |
| 18.08 | S1尚ACTIVE時，B1對LIVE L03提出 Start=N+60秒、Seconds=5（其餘0）並由S1立即接受；B1對LIVE L04另提 Start=N+5分鐘、Minutes=5（其餘0），先不接受 | L03有已接受Deal，L04有未接受BorrowRequest，供狀態變更的對照；end均由表單計算 | T3.3、T1.5 |
| 18.09 | A0 Deactivate S1，立即檢查B1、Seller視窗、商品、L03原Deal；再Reactivate S1 | session撤銷；新交易禁止，L04 pending取消，已接受L03條款/狀態不因停用而被取消；恢復不復活取消的request | T3.3、G5 |
| 18.10 | 恢復後、L03到期前，A0 Delete S1並確認；若L03已歸還，先讓S1用新密碼重新登入、按同規格重借/接受，再做刪除 | Seller刪除後既有L03 Deal保留原日期並繼續到期回收，其他商品不再公開，不能新借 | T3.3、T3.7、G5 |
| 18.11 | 到期後B1 Refresh，看L03 RETURNED並由My deals開Listing/Chat；查看Marketplace | 原Seller/借用/聊天保留；L03不得因自動歸還而重新LIVE，不能對刪除Seller產生新交易 | T1.7、T1.10、T3.3 |
| 18.12 | A0嘗試復活S1，B1嘗試從舊收藏Report/借用；A0 All deals、Reports、Activity log核對 | 被拒絕且沒有多出request/report；管理歷史仍在 | T3.3、T3.5、G1/G5 |

18.08–18.10是時間敏感區：先把管理頁與Buyer Deal頁開好，能在60秒內完成才用60秒；不熟悉則用N+3分鐘，等待時整理證據。不修改原已接受借期來縮短測試。

## 19．持久化、長時間項目與無法由GUI單獨證明的要求

| ID | 操作 / 輸入 | 預期結果 / 判定邊界 | 對應 |
|---|---|---|---|
| 19.01 | 全部關閉後重開同測試DB，以B1新密碼及A0登入 | B1歷史/書籤/收藏、聊天、通知處理、被刪帳號狀態、Admin審計均持續存在；沒有重新灌demo資料 | 持久化、G5 |
| 19.02 | B1再登入一次，記登入時間，保持視窗與電腦運作，8小時內不再對此帳號改密碼/停用；隔夜查看 | 依專案8小時session預設到期後回登入/受保護操作拒絕；此為可隔夜執行的PDF G1長測，不需阻塞其餘流程 | T1.2、G1 |
| 19.03 | 重查每一個Task對照表，補結果、證據檔名，將BLOCKED/NOT RUN另外列清單 | 沒執行的case不算PASS；某一Task有case不等於所有case都通過 | 全部Task |
| 19.04 | 如這輪也用於提交，檢查ZIP/source/README、GitHub網址、輸入輸出截圖、JavaDoc、JUnit結果及JaCoCo報告 | 這些屬提交/技術證據，不能用手動黑箱測試冒充JUnit 100%或>65%分支覆蓋 | 技術/提交要求 |

### 測試邊界表

| 要求 | 本流程能做甚麼 | 還需要甚麼證據 |
|---|---|---|
| 密碼必須雜湊、不存明文 | 錯密碼/改密碼/重登入等功能結果 | GUI不能證明儲存方式；需獨立安全檢查/資料儲存或既有測試證據，不能宣稱僅憑登入成功已驗證PBKDF2 |
| API層角色和ownership，不能只藏按鈕 | 錯角色登入、各角色資料隔離、舊session失效、過期畫面提交 | 任意object ID/他人session的API呼叫須另做公開服務介面的黑箱/安全測試；本文件不透過改DB/反射偽造GUI成功 |
| 所有競爭/重試冪等 | 雙Buyer搶同Giveaway、舊counter、重按完成/接受、UI+worker | 更大量並發、相同operation key重放等由服務介面測試補充；手動先後點擊不是所有並發時序 |
| Overdue紅色 | 10章可嘗試在due附近觀察 | worker很快回收，未捕捉中間狀態時標NOT RUN；需可控時間的服務/呈現測試補充，不改系統鐘/DB作假 |
| AI網路錯誤/壞JSON/429/超時/否定分類 | 正常6次真請求、零請求配置拒絕、label/原稿保留 | 確定性惡意回覆/壞格式需隔離mock provider或既有離線測試；不以反覆消耗真實配額製造 |
| 精確歷史計費/推薦演算法、可維護程式碼、正確schema、JUnit/JaCoCo、JavaDoc | 查看輸出是否合理、推薦比較、文件/檔案可用 | 演算法證明、代碼品質和覆蓋率不是單靠GUI可推出；另查文件及測試報告 |

## Task覆蓋索引（29個全部列出）

| Task | 需求與H增強的主要case |
|---|---|
| T1.1 Buyer Registration | 01.01–01.11：必填、全角色唯一、大小寫、強度、confirm、Residence optional |
| T1.2 Buyer Login | 01.12、02.06、16.05、18.01–18.02、19.02：成功/失敗/角色/狀態/expiry |
| T1.3 Browse Marketplace | 05.01、06.01–06.02、07.04–07.07、08.04、08.12、11.07：全部卡片欄、篩選、預覽、view、推薦、availability |
| T1.4 Listing Detail | 06.01–06.05、07.07、13.04–13.09：多入口、6圖、完整欄、seller reputation、適用操作、報告 |
| T1.5 Offer/Borrow/Claim + Chat | 06.06–06.11、08、09、10（含10.25）：三型請求、五筆上限、最終確認、Start+借期／end計算、私聊、正式提案/完整搜尋 |
| T1.6 Favourites/Bookmarks/Following | 06.03–06.05、07.03、08.16、13.08、19.01：現有/新商品、持久化、取消與移除歷史 |
| T1.7 My Deals | 08.10–08.14、09.05–09.07、10.14–10.20、12.01–12.03：重開、自還、自動歸還、提醒、search/filter |
| T1.8 Buyer Profile | 16.01–16.02、16.04–16.05、16.08–16.09：姓名密碼、avatar、current password、所有session撤銷 |
| T1.9 Buyer Notifications | 07.03、08.05–08.10、10.16–10.19、10.21–10.24、11.08、13.06–13.08、14：各類內容、過期拒絕一次通知、優先、badge、read/archive/delete |
| T1.10 Deal History | 08.14、09.07、10、12.01–12.07、可選10/25徽章、19.01：全部類型、日期/類別/seller、CSV/PDF、圖表、milestone |
| T1.11 Review/Rate Sellers | 08.13、11.01–11.07、11.13：完成資格、1–5星、文字、平均、匿名、有用/最近、不可重評 |
| T2.1 Seller Registration | 01.09–01.11：全域重名、相同驗證、Bio/meetup |
| T2.2 Seller Login | 01.13、07.08、16.06、18：角色/密碼/停用/刪除 |
| T2.3 Create Listing | 03.01–03.13、03.17–03.18、04：type欄位、必填、範圍、分類、草稿、預覽、封面/6圖/格式大小、pending |
| T2.4 AI Description | 03.14–03.17、17：short/medium/detailed、事實、編輯、Apply/Discard、確認、失敗保留、手動fallback |
| T2.5 My Listings | 05.06、07.08、08.12、08.15、10、13.09、15：全部狀態、可編輯/刪除、occupied保護、bulk、buyer preview |
| T2.6 Incoming Requests | 08、09、10：Sale/Lend/Claim、inspect/accept/decline/counter/chat、競爭和stale、通知及Buyer同步 |
| T2.7 Seller Profile | 16.03、16.06：姓名密碼/Bio/meetup、強度、重認證、avatar、全session登出 |
| T2.8 Seller Notifications | 03.18、05、08.14、09.07、10、11、13.07、14：審核/請求/評價/完成/移除、archive/search/category/priority/badge |
| T2.9 Seller Stats | 06.02、12.08–12.10、12.12：views/offers/completed/rating、bar/pie、metrics保存、PDF/XLSX、weekly/monthly |
| T2.10 Review Feedback | 11.08–11.13、17：reply/template、report、匿名收件人、3種sentiment、analytics |
| T3.1 Admin Login | 01.14、02.07、16.07、18.03/18.07：預置/普通Admin、角色、錯誤、狀態 |
| T3.2 Review/Approve | 05、07.01–07.02、08.16：完整內容、拒絕理由、確認/取消、submitted date/type/seller/category、批量approve/reject |
| T3.3 Manage Users | 02、16.07、18：add Buyer/Seller/Admin、edit/verified、role/status、bulk deactivate/delete、restore、activity、soft-delete歷史、hierarchy |
| T3.4 Admin Profile | 16.07：姓名/密碼、current password、meter、avatar、成功後登出 |
| T3.5 All Deals | 10.08、10C overdue觀察、12.11–12.12、18.11：跨使用者/三型、start/return、active/completed/overdue、CSV/XLSX |
| T3.6 Admin Notifications | 03.18、11.11、13、14、18：submission/report/account、category/date/urgent、priority/badge/archive |
| T3.7 All Listings | 04.04、13、18：代Seller建立/普通審核、任意可管理狀態edit、bulk/location/delete、下架理由/定向通知、版本 |
| T3.8 Seller Ratings | 11.06、11.12–11.13：使用者/score/date篩選、可追匿名、需理由hide、公開平均同步 |

### PDF Use Case快速對照

| PDF UC | 本文階段 |
|---|---|
| UC01 Login / UC02 Profile / UC03 Notification | 01–02、14、16、18–19 |
| UC04 Buyer registration / UC05 View listings / UC06 Chat | 01、06–08 |
| UC07 Sale / UC08 Borrow / UC09 Giveaway | 08 / 10 / 09 |
| UC10 Favourites-bookmarks / UC11 Following | 06–07、13 |
| UC12 Rate / UC13 History / UC14 Report listing | 11 / 12 / 13 |
| UC15 Seller registration / UC16 Create / UC17 Own listings / UC18 Incoming | 01 / 03–04 / 05、08、15 / 08–10 |
| UC19 AI description / UC20 Stats / UC21 Feedback | 03、17 / 12 / 11、17 |
| UC22 Approval / UC23 Users / UC24 All listings | 05、07 / 02、16、18 / 04、13 |
| UC25 Listing/review report resolution / UC26 Ratings / UC27 All deals | 11、13 / 11 / 10、12、18 |

## 附錄 A：不碰正式DB的獨立worker測試（重用L06，於18章前執行）

只有要額外覆蓋此已實作運作方式才做；不要直接雙擊預設 `start-worker.cmd`，它會使用正式DB。以下 classpath 命令明確指定測試DB：

```powershell
.\mvnw.cmd dependency:build-classpath '-Dmdep.outputFile=target/blackbox-classpath.txt'
$bbClassPath = 'target/classes;' + (Get-Content -Raw target/blackbox-classpath.txt).Trim()
& "$env:JAVA_HOME\bin\java.exe" '-Dmarketplace.db=data/blackbox-20261114.db' '-Dmarketplace.testMode=true' -cp $bbClassPath com.hkust.marketplace.MaintenanceMain
```

1. worker先運行，UI亦開著；B1重借L06，Start=N+60秒、Seconds=5（其餘0），由S1立即接受。
2. 關閉所有UI但保留worker，過due後重開Buyer查看：提醒與RETURNED已處理，只有一筆效果。
3. UI與worker一起Refresh/過幾秒，不重複通知/回收；Ctrl+C停止**這個worker**，不關其他不相關程序。
4. 對應T1.7、T1.9、G4/G5。純GUI之外的程序啟停是黑箱部署輸入，不需要改程式或DB。

## 附錄 B：建議證據與結果模板

每個case不必重拍同一張圖。以下一組輸入/輸出截圖可同時對應多個Task：

| 證據代號 | 內容 | 可覆用 |
|---|---|---|
| E01 | 重複跨角色username、弱密碼/confirm、有效登入 | T1.1–1.2、T2.1–2.2、T3.1 |
| E02 | 6圖封面2、三型表單、草稿恢復、PENDING/拒絕理由、批量批准 | T2.3、T2.5、T3.2 |
| E03 | short/medium/detailed的實際輸入輸出、edited Apply與Discard | T2.4 |
| E04 | 五個open offer、第六拒絕、舊counter失敗、最新75成交、競爭者取消 | T1.5、T1.7、T2.6 |
| E05 | 雙Buyer搶同G01、reservation釋放、唯一GIVEN Deal | T1.5、T2.6、並發 |
| E06 | 7天max/5秒request、未接受PENDING/COUNTERED過期REJECTED、五active/第六拒絕、離線提醒、restart後RETURNED | T1.5、T1.7、T1.9、T2.6、T2.8 |
| E07 | 3評價/匿名/回覆/三sentiment、hide前後平均 | T1.11、T2.10、T3.8 |
| E08 | 同篩選的UI、CSV/PDF/XLSX檔、統計圖/日期/徽章 | T1.10、T2.9、T3.5 |
| E09 | S03舊報告拒絕、定向通知、刪除lender後歷史及不復活 | T1.9、T3.3、T3.7、G5 |
| E10 | 普通Admin被拒越級、profile改密碼前後兩session、三角色通知archive | T1.8、T2.7、T3.3–3.4、共享通知 |

```text
Case ID:
Task / UC:
版本(commit):
測試DB / 帳號:
前置條件是否已達成:
實際輸入/當次N及起止時間:
預期結果:
實際結果:
PASS / FAIL / BLOCKED / NOT RUN:
截圖/影片/輸出檔名:
異常訊息與重現步驟:
恢復到的狀態 / 下一個可繼續case:
```

若主交易失敗，後續歷史/評價/統計可能只是 **BLOCKED（前置未成立）**，不要重複報成多個獨立bug。若不小心刪了應重用的資料，重新用另一個測試DB名稱開始那個受影響分支，保留原FAIL證據，不在原DB手工改狀態把它「補成通過」。
