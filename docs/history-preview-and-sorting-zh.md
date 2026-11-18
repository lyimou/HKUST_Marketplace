# 版本紀錄、詳情／預覽與排序修正（2026-11-17）

本次對應 Task 3.7 的 Version History、Task 3.2 的 Content Review、Task 2.3 的 Listing Preview、Task 2.5 的 View as Buyer，以及共用介面的可讀性與互動一致性要求。課程題目與 Activity 1 原始資料另行保存，不需要放回程式 repo。

| 項目 | 核對與修改 |
|---|---|
| 1．Version history 可讀性 | 原本直接展示 `before_json`／`after_json`，不便閱讀。現改為 **Date／Changed by／Changes**，修改者顯示 username 和姓名，Changes 列出有變更的欄位。選取一筆，按 **View selected changes**，可查看、捲動及複製完整修改前／後內容。價格使用 HKD、借期使用天／時／分／秒、日期使用香港時間、狀態使用英文名稱。技術欄位噪音不再列出，舊格式損壞時提供可讀的提示。 |
| 2．Admin 的 View as buyer／details | 符合審核用途，改為 **View details**。All listings 和 Review submissions 均顯示已儲存的完整刊登資料、全部照片、描述、審核原因、建立／提交／更新／公開日期，以及管理員可見的 reference、seller username、revision。沒有買家的交易按鈕，也不會增加 buyer view count。 |
| 3．Seller 詳情與預覽不同 | Task 2.5 明確要求 View as Buyer，因此保留並拆清用途。**View details** 顯示目前已儲存的實際狀態和管理資料；**View as buyer** 預覽已儲存內容；編輯器的 **Preview as buyer** 預覽目前輸入。兩種預覽共用版面，並分別標明 Saved listing preview／Unsaved editor preview。 |
| 4．批量選取提示 | 所有共用表格均在上方顯示 **Select multiple rows: hold Ctrl and click. Use Shift to select a continuous range.** 支援批次操作的刊登、帳號及通知頁均可看到提示。多選後使用相應的批量按鈕；單筆 Edit／View 動作仍操作目前選取的項目。 |
| 5．ID 排成 1、10、11、2 | 確認是 bug。原本每個 cell 都是字串，JavaFX 依文字比較。現在畫面仍顯示可讀文字，但 comparator 比較原始數值；ID、金額、數量、評分、借期、日期、Yes／No 等各按資料排序。標題及 username 仍按文字排序。Refresh 或搜尋／篩選後保留目前的排序選擇。 |

## 詳情與預覽如何使用

- **Admin → Review submissions／All listings → View details**：審核或管理已儲存的完整資料。
- **Seller → My listings → View details**：查看已儲存的實際刊登狀態和審核原因。
- **Seller → My listings → View as buyer**：查看已儲存內容的買家版面。
- **Seller → Edit selected → Preview as buyer**：查看目前尚未儲存的輸入；不是舊資料的副本。

尚未公開的商品不會捏造 posting time，會顯示 **`YYYY-MM-DD HH:mm:ss (after approval)`**。已有公開時間的商品繼續顯示真實時間。未公開草稿／待審／被拒商品的買家預覽會模擬核准後的外觀，並有文字說明；預覽不會真的批准商品、改狀態或讓買家交易。實際狀態及原因請查看 **View details**。

兩種預覽都使用共用的買家內容，包括照片、描述、公開欄位、賣家評分與 Seller reviews。預覽是唯讀的，不提供會建立 offer／borrow／claim 的操作，也不向買家版面混入內部審核原因。Seller reviews 仍開獨立視窗，不切換外層主頁。

## 版本紀錄的操作和限制

1. Admin 在 **All listings** 選取商品，按 **Version history**。
2. 按日期或修改者搜尋／篩選，選取一筆紀錄。
3. 按 **View selected changes**，查看每個有變更欄位的 **Before／After**。

紀錄來源及既有 SQLite 資料沒有重寫。歷史照片原本只儲存數量，故現在仍只比較照片數；如果換照片但張數相同，不能由舊紀錄重建照片內容，畫面會明確說明。這次沒有新增歷史照片備份功能。

## 排序的操作和驗證

點擊欄位標題切換排序。ID 升序應為 **1、2、3、…、10、11**，價格及評分按數值比較。空值、不適用價格及 N/A 在升序中排最後，降序則依 JavaFX 的反向排序排前；合法的 HK$0 不會被當成空值。文字標題中的數字仍屬於標題文字，不會套用 ID 的數值規則。

新增 `GridSortPresentationTest`、`ListingDetailPresentationTest` 及 `VersionHistoryPresentationTest`；真實 JavaFX 測試亦會使用含兩位數 ID 的帳號列表、升／降序、Refresh、搜尋／清除搜尋、未儲存預覽、Admin detail 及版本紀錄視窗。完整結果與重跑命令見 [測試報告](test-results.md)。測試使用隔離 SQLite 資料庫及本機 AI 模擬服務，不消耗真實 LLM 配額。

最後完整 clean verify 於香港時間 **2026-11-17 23:51:34** 完成：**318/318 通過，0 failure、0 error、0 skipped；分支覆蓋率 79.90%，行覆蓋率 84.67%**。JavaDoc 亦已重新產生。這些是自動化回歸結果，不等於重新執行整份人工黑箱測試。

本輪隔離測試的操作畫面：

- [ID 數值升序與多選提示](screenshots/admin-numeric-sort.png)
- [Admin 已儲存的完整 listing 詳情](screenshots/admin-listing-details.png)
- [可讀版本列表](screenshots/admin-version-history.png)
- [完整修改前／後內容](screenshots/admin-version-changes.png)
- [未儲存的買家預覽與日期 placeholder](screenshots/seller-unsaved-preview.png)
