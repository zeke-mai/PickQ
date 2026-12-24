# PickQ

Android 8.0+ 本地刷题应用。 [下载 APK](https://github.com/zeke-mai/PickQ/releases/latest)

## 功能

- 导入 `.xls` / `.xlsx`，支持其他应用“打开”或“分享”给 PickQ。
- 导入前预览格式问题与重复题，显示工作表、行号和详情；**只检查当前文档内重复，不与已有题库比较**。
- 顺序练习、随机练习和错题练习分别保存作答。可左右滑动或点击底部箭头切题，点击已做题数或上拉底栏打开题号总览。
- 支持编辑题目、搜索题干和题号、选项乱序、答对自动跳转。已掌握的题可移到斩题库，恢复前会从练习和模拟考试中排除。
- 模拟考试支持按题型组卷和自动分配总分，交卷后可查看成绩和考试记录。
- 可改名、分组、合并题库，导入解析或导出 Excel。删除文件夹会将其中的题库移回未分组。
- 总设置提供四种主题颜色和暗黑模式。窄屏下练习栏按需分行，横屏导入预览支持左右分栏。
- 支持应用内在线更新。云端题库暂为预留入口。

## 题库格式

支持题干、题型、选项 A–H、正确答案、解析、章节和难度，非必要列可省略；兼容“试题内容 / 试题类型 / 正确选项”等表头及旧 XLS 材料题。

支持单选、多选、不定项、判断、填空、简答、排序、计算和论述。格式错误题不导入，文档内完全重复题默认跳过，可选择保留；缺少标准答案的题使用人工判分。

### 题目图片

题干、选项、参考答案和解析可在文字中插入一个或多个图片标签，例如 `如图所示 <img href="https://example.org/figure.png" alt="电路图">，求电流大小。` 也支持 `<img src="…">`。已导入的题目保留了原标签，无需重新导入。直接粘贴在 Excel 中的嵌入图片暂不支持。

- 打开题目详情或练习时，应用会向图片地址请求文件。练习会同时准备相邻题目。支持公开的 HTTPS 和 HTTP 图片链接，推荐 HTTPS，单张图片最大 8 MB。
- 首次加载成功后，图片会保存在应用私有目录。再次查看时先显示已保存的图片，再按需后台更新。断网、链接失效或返回无效内容时保留旧图。首次加载失败时，恢复联网后可重新打开题目重试。
- 缓存按完整链接区分。编辑和导出 Excel 时保留原始标签，导出文件不包含缓存图片。卸载或清除应用数据会删除本机缓存。

## 项目结构

原生 Android View 界面，Java 源码位于 `app/src/main/java/com/pickq/`。

| 模块 | 主要文件 |
| --- | --- |
| 启动、页面切换与本地状态 | `MainActivity`、`ScreenLayout` |
| 主题、控件与动效 | `ExpressiveTheme`、`MaterialComponents`、`UiMotion`、`res/animator/` |
| 首页与题库管理 | `LibraryScreen`、`HomeActions`、`CutQuestions`、`DuplicateQuestions` |
| Excel 读写与导入预览 | `ExcelImporter`、`Xlsx`、`ImportReview`、`ImportPreview`、`BankWorkbook` |
| 练习与判分反馈 | `PracticeNavigation`、`OptionRow`、`QuestionOverview`、`PracticeAnswerViews`、`PracticeResults` |
| 图文排版与本地图片缓存 | `ImageTags`、`QuestionText`、`QuestionImages`、`QuestionImageStore` |
| 模拟考试 | `ExamFlow`、`ExamAllocation`、`ExamHistory` |

界面和导入流程的 Robolectric 测试位于 `app/src/test/`。独立的 Excel 解析、格式校验和滑动测试位于 `tests/`，运行命令见 [Android 工作流](.github/workflows/android.yml)。

## 构建与发布

需要 JDK 17、Android SDK 34，SDK 路径配置在 `local.properties`。

```sh
./gradlew testDebugUnitTest assembleDebug lintDebug
```

提交主分支或 PR 自动测试构建；推送 `v*` 标签自动签名发布。仓库 Actions Secrets：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。后续版本必须沿用同一签名。更新仓库可由 `UPDATE_REPO=账号/仓库` 指定，也可在应用总设置修改。

## 数据说明

题库和练习记录保存在本机。卸载会清除应用数据。导出 Excel 会保存题目、选项、标准答案和解析等内容，不包含作答、错题和考试记录。未交卷考试不跨进程保存。第三方依赖见 [THIRD_PARTY.md](THIRD_PARTY.md)。
