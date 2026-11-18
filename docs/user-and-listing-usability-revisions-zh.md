# 用戶管理與刊登介面修正（2026-11-17）

本次逐項參照課程 `requirement.txt` 和 `HKUST-Marketplace-Activity1-Group46.pdf`。這兩份課程原始資料另行保存，不是啟動程式所需的檔案。下表區分明確要求、合理的介面改善，以及不能直接改變的既定規則。

| 項目 | 核對結果與實際處理 |
|---|---|
| 1．密碼提示列出 symbol | 合理。PDF 第 6 頁 G2 將 symbol 定義為非字母數字、非空白字元。提示現在列出全部 ASCII 標點符號，並明確說明其他符合定義的字元也接受；沒有把原有規則縮成 ASCII 白名單。註冊、管理員新增帳號和修改密碼共用這份提示；輸入有效密碼後仍保留規則說明。 |
| 2．最小視窗看不到 column | 屬於友善介面改善。列表保留可讀欄寬，超出視窗時提供橫向捲軸；捲到右側即可查看最後的欄位。這不代表將全部欄位強行壓進最小視窗。 |
| 3．管理員查看用戶詳情 | 符合 Task 3.3、PDF 第 52 頁 UC-23。新增 **View selected user**，顯示角色資料、頭像、建立／登入時間、listing／deal 數及最近最多 20 筆相關活動。API 使用明確欄位查詢，不選取密碼 hash、session token 等憑證。 |
| 4．管理員編輯 bio 等 | 符合 UC-23 的 permitted profile data。**Edit selected user** 可修改姓名；BUYER 額外修改 residence，SELLER 額外修改 bio 和 preferred meet-up locations。修改維持角色及管理員層級限制，欄位不合法時不會部分保存。 |
| 5．Verified seller | Task 1.3／1.4 要求展示 HKUST Verified 標記；PDF 第 37 頁指出不能只因提供 email 自動授予。目前由管理員在核實身份後手動設定，在刊登卡片和詳情展示。它不是評分、商品品質或交易保證。編輯 BUYER／ADMIN 時沒有這個選項，API 也不會把這兩類帳號設為 Verified seller。 |
| 6．Preview 的 Seller reviews 改變外層頁面 | 已修正為獨立 **Seller reviews** 彈窗，原來的列表／編輯頁保留。這個公開評價視窗不展示隱藏評價，匿名買家的身份也會遮蔽；可讀取完整評價和賣家回覆。 |
| 7．Photos 為 Required fields | Task 2.3 將 Photos 列在 Required fields；正式提交現在要求 1–6 張合法 JPG／PNG，管理員核准也會重驗。PDF 第 38 頁的「when photos exist」位於準備／儲存草稿流程，所以未完成的 draft 仍可沒有照片。既有無圖資料不會自動刪除；之後提交、核准或完整修改時須補圖。 |
| 8．圖片顯示原檔名 | 合理且已改善。當次上傳顯示 `xxx.jpg`／`xxx.png` 等原檔名，只顯示檔名、不顯示本機完整路徑；封面標記、改封面及刪圖會同步對應圖片。多圖上傳若有一張不合法，整批不會部分加入。**限制：資料庫目前只保存圖片內容，沒有保存原始檔名，所以重新打開既有商品時仍使用 `Photo N` 備用名稱。** |
| 9．Sell 的 price 必須大於 0？ | 不採納。PDF 第 38 頁 UC-16 明確寫 nonnegative price；第 20 頁 UC-07 的 sale offer 也是 nonnegative。保留 HK$0–HK$1,000,000。HK$0 的 SELL 仍透過 offer／accept 完成 Bought／Sold 交易；GIVEAWAY 則使用 claim／accept 的 Received／Given 流程，不因輸入 0 自動換類型。 |

第 1 項列出的 ASCII symbols 為：

```text
! " # $ % & ' ( ) * + , - . / : ; < = > ? @ [ \ ] ^ _ ` { | } ~
```

## 開啟及操作

1. 在專案根目錄使用既有 `start.cmd` 或 `mvnw.cmd javafx:run` 啟動；重新啟動後才會使用修改後的程式。
2. 管理員登入後，進入 **Manage users**，選取帳號，按 **View selected user** 或 **Edit selected user**。
3. Seller 的編輯視窗提供 bio、meet-up locations 和身份驗證選項；Buyer 只提供 residence；Admin 不提供 seller 專用欄位。自己的帳號仍透過 **Manage profile** 修改；普通管理員不能修改其他管理員，SUPER_ADMIN 可管理普通管理員。
4. 將主視窗縮到支援的最小尺寸，列表下方可向左右捲動；寬表格不會因強制壓縮而把後方欄位變得不可用。
5. Seller 建立商品時可先儲存無圖 draft，正式 Submit 前加入至少一張照片。Preview 的 **Seller reviews** 會開新視窗，關閉後原頁面保留。

## 驗證與範圍

新增管理員資料遮蔽及角色編輯、正式刊登照片限制、symbol 提示、圖片檔名與匿名評價的回歸測試。既有成功刊登測試改用有效的測試 PNG；非法輸入案例保留。真實 JavaFX 測試會縮小視窗、使用列表捲軸、開啟帳號詳情、編輯 seller bio，並確認非 seller 沒有 Verified seller 選項及評價彈窗不改變主頁。

最新的完整結果及重跑命令見 [測試報告](test-results.md)。測試使用隔離 SQLite 資料庫和本機 AI 模擬服務，不讀取真實密鑰、不消耗 LLM 配額、不修改本機正式資料。

本輪最終 clean verify 於香港時間 **2026-11-17 21:11:57** 完成：**295/295 通過，0 failure、0 error、0 skipped；整體分支覆蓋率 78.47%，行覆蓋率 82.33%**。JavaFX 也有實際操作上述視窗。這是自動化回歸結果，不等於已重跑整份人工黑箱驗收。

其後於 **21:15:31** 補跑單獨 JavaFX verify，加入等待 Windows 完成縮放及實際 scene 寬度的斷言，再確認最小視窗的水平捲軸。最小視窗截圖的內容區實測為 **986×683**，不是尚未縮小的原畫面；覆蓋率數值維持不變。

本輪隔離測試產生的畫面：

- [密碼規則及買家註冊](screenshots/registration-buyer.png)
- [賣家註冊](screenshots/registration-seller.png)
- [最小主視窗及列表最右欄](screenshots/admin-minimum-window.png)
- [管理員查看 seller 詳情](screenshots/admin-account-details.png)
- [Seller preview 的獨立評價視窗](screenshots/seller-preview-reviews.png)
