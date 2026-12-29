package app.shiyin.vow

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import app.shiyin.vow.core.*
import app.shiyin.vow.data.DeviceStore
import app.shiyin.vow.data.Vault
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

class JourneyTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as LocalApplication
    private val server get() = app.transport
    private val ui = createAndroidComposeRule<MainActivity>()
    private val isolated = object : ExternalResource() {
        override fun before() = app.reset()
        override fun after() {
            val dir = app.noBackupFilesDir
            check(dir.parentFile == app.cacheDir && dir.name.startsWith("ui-"))
            dir.deleteRecursively()
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(isolated).around(ui)
    private lateinit var vm: ShiyinModel
    private fun state(predicate: ShiyinModel.() -> Boolean) {
        ui.waitUntil(12_000) { ui.runOnIdle { predicate(vm) } }
    }
    private fun settle() = state { tasks.isEmpty() && !working && !loading }
    private fun label(name: String) = ui.onNodeWithText(name)
    private fun heading(name: String) = ui.onNode(hasText(name) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    private fun icon(name: String) = ui.onNodeWithContentDescription(name)
    private fun tap(name: String) = label(name).performScrollTo().performClick()
    private fun hideKeyboard() {
        ui.runOnIdle {
            val w = ui.activity.window
            WindowCompat.getInsetsController(w, w.decorView).hide(WindowInsetsCompat.Type.ime())
        }
        ui.waitForIdle()
    }
    private fun screen(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "1") return
        ui.waitForIdle()
        Thread.sleep(640)
        ui.waitForIdle()
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        app.cacheDir.resolve("check-$name.png").outputStream().use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        }
        bitmap.recycle()
    }
    private fun closeSheet() {
        icon("关闭").performClick()
        state { panel == null }
    }
    @Before fun load() {
        vm = ui.runOnIdle { ViewModelProvider(ui.activity)[ShiyinModel::class.java] }
        state { ready }
        hideKeyboard()
        ui.waitUntil(5_000) { ui.onAllNodesWithText("誓言簿").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(vm.records.isEmpty())
        assertTrue(vm.directory.profiles.isEmpty())
        assertTrue(server.requests.isEmpty())
    }

    private fun selectDefaultTitle() {
        icon("誓言标题").performScrollTo().performClick()
        ui.waitUntil(3000) {
            icon("誓言标题").fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange] ==
                TextRange(0, DEFAULT_TITLE.length)
        }
        icon("誓言标题").assertIsFocused()
    }
    private fun write(title: String = "春日之约") {
        selectDefaultTitle()
        icon("誓言标题").performTextInput(title)
        icon("誓言正文").performTextReplacement("我愿每年春天种一棵树。")
        icon("发誓人").performTextReplacement("印章测试")
        hideKeyboard()
        assertEquals(title, vm.draft.title)
        assertEquals("印章测试", vm.draft.by)
    }
    private fun confirm() {
        tap("核对誓言")
        state { panel == Panel.CONFIRM }
        label("签署后，标题、正文和署名不能修改。").assertExists()
    }
    private fun sign() {
        tap("签署誓言")
        state { current != null && !working && !busy }
        assertTrue(vm.owns)
        assertEquals(Draft(), vm.draft)
        assertEquals(1, vm.records.size)
        assertFalse(vm.current!!.ready)
    }

    @Test fun settingsAndHelpReturnToTheSameDraft() {
        icon("誓言正文").performTextReplacement("仅用于检查返回后的草稿。")
        hideKeyboard()
        icon("设置").performScrollTo().performClick()
        label("版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）").assertExists()
        screen("settings")
        ui.onNode(hasText("誓言印章") and hasClickAction()).performScrollTo().performClick()
        state { panel == Panel.HELP }
        icon("返回").performClick()
        state { panel == Panel.SETTINGS }
        label("完成").performClick()
        state { panel == null && tab == Tab.WRITE }
        icon("使用说明").performScrollTo().performClick()
        tap("查看示例凭证")
        state { !working && origin == Origin.EXAMPLE }
        icon("返回").performClick()
        state { current == null && tab == Tab.WRITE }
        assertEquals("仅用于检查返回后的草稿。", vm.draft.text)
        assertTrue(server.requests.isEmpty())
    }

    @Test fun windowRecreationKeepsDraftAndReviewWithoutSigning() {
        write()
        val original = vm.draft
        confirm()
        ui.activityRule.scenario.recreate()
        vm = ui.runOnIdle { ViewModelProvider(ui.activity)[ShiyinModel::class.java] }
        state { panel == Panel.CONFIRM && draft == original }
        heading("春日之约").assertExists()
        ui.onNode(hasText("返回修改") or hasContentDescription("返回修改")).performClick()
        state { panel == null && tab == Tab.WRITE }
        icon("誓言正文").assertTextContains(original.text)
        icon("发誓人").assertTextContains(original.by)
        label("誓言簿").performClick()
        state { tab == Tab.BOOK }
        label("写誓言").performClick()
        state { tab == Tab.WRITE && draft == original }
        assertTrue(vm.directory.profiles.isEmpty())
        assertTrue(vm.records.isEmpty())
        assertTrue(server.requests.isEmpty())
    }

    @Test fun privacyOldDeviceAndLicenseGuidesAreAvailableOffline() {
        label("誓言簿").performClick()
        state { tab == Tab.BOOK }
        tap("怎样带回旧誓言？")
        label("请先保留原来的 App").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("文件不含私钥或链接管理权限", substring = true).performScrollTo()
        screen("restore")
        label("写誓言").performClick()
        icon("使用说明").performScrollTo().performClick()
        state { panel == Panel.HELP }
        screen("help")
        tap("数据与隐私")
        state { panel == Panel.PRIVACY }
        heading("原文何时会离开设备？").assertIsDisplayed()
        ui.onNodeWithText("Android 密钥库", substring = true).assertExists()
        screen("privacy")
        heading("停用与移除").performScrollTo().assertIsDisplayed()
        screen("privacyScrolled")
        icon("返回").performClick()
        state { panel == Panel.HELP }
        tap("怎样带回旧誓言？")
        label("请先保留原来的 App").assertExists()
        tap("开源组件与许可")
        state { panel == Panel.LICENSES }
        screen("licenses")
        tap("誓言印章与凭证阅读器")
        state { panel == Panel.LICENSE }
        ui.onNodeWithText("hello@quietengine.site", substring = true).assertExists()
        icon("返回").performClick()
        state { panel == Panel.LICENSES }
        tap("GNU 通用公共许可证第 3 版")
        state { panel == Panel.LICENSE }
        ui.onNodeWithText("Version 3, 29 June 2007", substring = true).assertExists()
        ui.onNodeWithText("END OF TERMS AND CONDITIONS", substring = true).assertExists()
        icon("返回").performClick()
        state { panel == Panel.LICENSES }
        tap("@noble/ed25519")
        state { panel == Panel.LICENSE }
        ui.onNodeWithText("The MIT License", substring = true).assertExists()
        icon("返回").performClick()
        state { panel == Panel.LICENSES }
        icon("搜索组件").performTextReplacement("BOUNCY")
        hideKeyboard()
        label("@noble/ed25519").assertDoesNotExist()
        ui.onNodeWithText("org.bouncycastle:", substring = true).performClick()
        state { panel == Panel.LICENSE }
        ui.onNodeWithText("The Legion of the Bouncy Castle", substring = true).assertExists()
        screen("license")
        icon("返回").performClick()
        state { panel == Panel.LICENSES }
        icon("搜索组件").assertTextContains("BOUNCY")
        icon("返回").performClick()
        state { panel == Panel.HELP }
        closeSheet()
        assertTrue(server.requests.isEmpty())
        assertTrue(vm.directory.profiles.isEmpty())
        assertTrue(vm.records.isEmpty())
    }

    @Test fun firstSignatureRetryRecognitionAndSearch() {
        screen("write")
        write()
        screen("title")
        confirm()
        label("将创建「我的签名」").assertExists()
        assertTrue(server.requests.isEmpty())
        ui.onNode(hasText("返回修改") or hasContentDescription("返回修改")).performClick()
        state { panel == null }
        assertTrue(vm.directory.profiles.isEmpty())
        confirm()
        screen("confirm")
        sign()
        val v = vm.current!!.vow
        assertEquals("春日之约", v.title)
        assertEquals("我愿每年春天种一棵树。", v.text)
        assertEquals("印章测试", v.by)
        assertEquals("我的签名", vm.directory.profile(v.key)?.name)
        assertArrayEquals(v.id.unhex(32), server.requests.single().body)
        label("已签署，尚未收到回执").assertExists()
        icon("分享").assertDoesNotExist()
        screen("offline")
        server.accept = true
        tap("重新提交")
        state { !busy && current?.evidence == true }
        label("已签署，等待比特币记录").assertExists()
        assertEquals(v.doc, vm.current!!.vow.doc)
        assertNotNull(vm.current!!.entry.received)
        assertArrayEquals(v.id.unhex(32), server.requests[1].body)
        assertEquals(2, server.requests.count { it.body != null })
        screen("stamped")
        icon("签名详情").performClick()
        screen("signature")
        tap("认领这份誓言")
        state { claimed && !working }
        label("认领成功").assertExists()
        label("本次结果只在当前页面显示。").assertExists()
        screen("claim")
        closeSheet()
        icon("返回").performClick()
        state { tab == Tab.BOOK && current == null }
        icon("搜索标题、正文或署名").performTextReplacement("我的签名")
        label("没有找到相关誓言").assertExists()
        icon("搜索标题、正文或署名").performTextReplacement("春日")
        icon("搜索标题、正文或署名").performImeAction()
        icon("搜索标题、正文或署名").assertIsNotFocused()
        hideKeyboard()
        label("春日之约").assertExists()
        screen("search")
        icon("搜索标题、正文或署名").performTextReplacement("另一份")
        label("春日之约").assertDoesNotExist()
        icon("清空搜索").performClick()
        tap("春日之约")
        assertEquals(v.doc, vm.current!!.vow.doc)
        assertFalse(vm.claimed)
        label("已认领").assertDoesNotExist()
        val storage = DeviceStore(app)
        try {
            val saved = Vault(storage)
            val reopened = saved.load()
            assertEquals(v.doc, reopened.records.single().vow.doc)
            assertEquals(Draft(), reopened.draft)
            SignerCheck.claim(v, saved.signer(v.key))
            assertTrue(runCatching { saved.forExport(v.id) }.isFailure)
        } finally { storage.close() }
    }

    @Test fun importOpensHtmlInReaderAndBackupOnReceipt() {
        val entry = server.sample
        val dir = app.cacheDir.resolve("certificates/ui-" + randomBytes(8).hex)
        check(dir.mkdirs())
        try {
            for (format in listOf(Format.HTML, Format.JSON)) {
                val file = dir.resolve("example" + format.suffix)
                file.writeBytes(Attachment.encode(entry, format) { vm.asset("LetterKit.html") }.bytes)
                val uri = FileProvider.getUriForFile(app, app.packageName + ".export", file)
                ui.runOnIdle { vm.importFile(uri) }
                state { !working && origin == Origin.IMPORT && current?.id == entry.id }
                assertEquals(format == Format.HTML, vm.preview)
                if (format == Format.HTML) {
                    icon("关闭预览").assertIsDisplayed()
                    ui.waitUntil(12_000) {
                        ui.onAllNodesWithText("正在打开凭证…").fetchSemanticsNodes().isEmpty()
                    }
                    screen("importPreview")
                    icon("关闭预览").performClick()
                } else screen("importBackup")
                label("离线核验通过").assertExists()
                label("收进誓言簿").assertExists()
                icon("分享").assertDoesNotExist()
                icon("返回").performClick()
                state { current == null && tab == Tab.BOOK }
                assertTrue(vm.records.isEmpty())
            }
            assertTrue(server.requests.isEmpty())
        } finally { dir.deleteRecursively() }
    }

    @Test fun writeAndReviewWithExistingSignature() {
        label("我的密钥").performClick()
        tap("创建密钥")
        icon("密钥名称").performTextReplacement("我的签名")
        icon("密钥名称").performImeAction()
        tap("创建")
        state { panel == null && directory.profiles.size == 1 }
        label("写誓言").performClick()
        icon("誓言正文").performTextReplacement("我愿每年春天种一棵树。")
        icon("发誓人").performTextReplacement("印章测试")
        icon("发誓人").performImeAction()
        icon("誓言标题").assertIsNotFocused()
        hideKeyboard()
        icon("使用说明").performScrollTo()
        screen("filled")
        selectDefaultTitle()
        screen("selection")
        icon("誓言标题").performTextInput("春日之约")
        icon("誓言标题").performImeAction()
        icon("誓言正文").assertIsFocused()
        hideKeyboard()
        assertEquals("春日之约", vm.draft.title)
        confirm()
        heading("春日之约").assertExists()
        label("使用「我的签名」签署").assertExists()
        screen("reviewDraft")
        ui.onNode(hasText("返回修改") or hasContentDescription("返回修改")).performClick()
        state { panel == null && draft.title == "春日之约" }
        assertEquals("我愿每年春天种一棵树。", vm.draft.text)
        assertTrue(server.requests.isEmpty())
    }

    @Test fun clearTitleAndSignWithDefaultAfterReview() {
        tap("核对誓言")
        icon("誓言正文").assertIsFocused()
        label("请写下你的誓言。").assertExists()
        icon("誓言正文").performTextReplacement("我愿每年春天种一棵树。")
        hideKeyboard()
        tap("核对誓言")
        icon("发誓人").assertIsFocused()
        label("请填写姓名或昵称。").assertExists()
        icon("发誓人").performTextReplacement("印章测试")
        icon("发誓人").performImeAction()
        icon("誓言标题").assertIsNotFocused()
        hideKeyboard()
        selectDefaultTitle()
        icon("誓言标题").performTextInput("临时标题")
        icon("清空标题").performClick()
        icon("誓言标题").performImeAction()
        icon("誓言正文").assertIsFocused()
        hideKeyboard()
        assertEquals(DEFAULT_TITLE, vm.draft.title.effectiveTitle)
        confirm()
        heading(DEFAULT_TITLE).assertExists()
        assertTrue(vm.directory.profiles.isEmpty())
        assertTrue(server.requests.isEmpty())
        screen("defaultReview")
        sign()
        assertEquals(DEFAULT_TITLE, vm.current!!.vow.title)
        assertEquals("我愿每年春天种一棵树。", vm.current!!.vow.text)
        assertEquals("印章测试", vm.current!!.vow.by)
        assertEquals(1, server.requests.count { it.body != null })
        screen("defaultSigned")
        icon("签名详情").performClick()
        tap("认领这份誓言")
        state { claimed && !working }
        screen("defaultClaim")
        closeSheet()
        label("已认领").assertExists()
    }

    @Test fun shareGrantSurvivesLostAckAndStopsBeforeRemoval() {
        server.accept = true
        write()
        confirm()
        sign()
        assertTrue(vm.current!!.publishable)
        icon("分享").performClick()
        label("发送凭证文件").assertDoesNotExist()
        screen("share")
        server.loseAck = true
        tap("创建进度二维码")
        state { alert != null && !busy }
        val pending = requireNotNull(vm.current!!.history.grant)
        assertFalse(pending.confirmed)
        assertTrue(vm.link.isEmpty())
        assertEquals(1, server.requests.count { it.share })
        label("好").performClick()
        server.loseAck = false
        tap("创建进度二维码")
        state { panel == Panel.QR && !busy }
        assertEquals(pending.url, vm.link)
        assertTrue(vm.current!!.history.grant!!.confirmed)
        icon("查看誓言进度的二维码").assertExists()
        screen("qr")
        assertArrayEquals(server.requests.filter { it.share }[0].body, server.requests.last().body)
        ui.runOnIdle { vm.back() }
        state { panel == Panel.SHARE }
        tap("停用进度链接")
        label("停用链接").performClick()
        state { !busy && current?.history?.grant == null }
        assertEquals("", vm.link)
        tap("创建进度二维码")
        state { panel == Panel.QR && !busy }
        assertNotEquals(pending.url, vm.link)
        ui.runOnIdle { vm.back() }
        closeSheet()
        server.denyStop = true
        icon("更多操作").performClick()
        label("从本机移除").performClick()
        label("移除并停用链接").performClick()
        state { !busy && alert != null }
        assertNotNull(vm.current!!.history.grant)
        label("好").performClick()
        server.denyStop = false
        icon("更多操作").performClick()
        label("从本机移除").performClick()
        label("移除并停用链接").performClick()
        state { !busy && records.isEmpty() && current == null }
        assertEquals(1, vm.directory.profiles.size)
        assertEquals(3, server.requests.count { it.url.endsWith("/stop") })
    }

    @Test fun sixBatchConfirmationsDoNotCreateALetter() {
        server.accept = true
        server.confirmations = 3
        write()
        confirm()
        sign()
        label("已签署，正在确认").assertExists()
        label("比特币已确认 3 / 6 次").assertExists()
        screen("progress")
        tap("证明过程")
        val requests = server.requests.size
        tap("从原文到区块")
        state { panel == Panel.TRACE }
        val browser = android.webkit.WebView.getCurrentWebViewPackage()
        if ((browser?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0) >= 120) {
            ui.waitUntil(5000) { server.requests.size >= requests + 2 }
            assertTrue(server.requests.drop(requests).all { it.url.contains("/api/blocks/") && it.body == null })
        } else if (browser == null) {
            label("1　签署誓言").assertExists()
        }
        ui.runOnIdle { vm.back() }
        tap("查看每次确认")
        screen("three")
        server.confirmations = 6
        tap("更新进度")
        state { !busy && current?.history?.observation?.confirmations == 6 }
        assertFalse(vm.current!!.entry.complete)
        assertNull(vm.current!!.entry.proof)
        assertFalse(vm.current!!.ready)
        closeSheet()
        label("正在等完整证明").assertExists()
        label("保存凭证").assertDoesNotExist()
        label("预览凭证").assertDoesNotExist()
        screen("waiting")
        ui.runOnIdle { vm.export(Format.HTML) }
        settle()
        assertNull(vm.awaitingSave)
        icon("更多操作").performClick()
        label("导出备份").assertDoesNotExist()
        assertEquals(1, server.requests.count { it.url.endsWith("/digest") })
    }

    @Test fun oldLetterProofDetailsAndStickyReviewConflict() {
        label("誓言簿").performClick()
        screen("emptyBook")
        tap("查看示例凭证")
        state { !working && current != null }
        assertEquals(Origin.EXAMPLE, vm.origin)
        assertNull(vm.current!!.vow.title)
        assertTrue(vm.current!!.entry.complete)
        assertFalse(vm.owns)
        label("我的誓言").assertDoesNotExist()
        label("离线核验通过").assertExists()
        icon("分享").assertDoesNotExist()
        screen("legacy")
        tap("证明过程")
        tap("查看每次确认")
        label("文件内的 6 个区块依次相连，已逐个核对。").assertExists()
        screen("six")
        tap("凭证详情")
        label("文件指纹 · SHA-256").assertExists()
        ui.runOnIdle { vm.back() }
        label("文件内的 6 个区块依次相连，已逐个核对。").assertExists()
        closeSheet()
        assertTrue(server.requests.isEmpty())
        tap("收进誓言簿")
        state { !working && origin == Origin.BOOK }
        assertFalse(vm.owns)
        server.conflict = true
        tap("联网复核")
        state { !busy && current?.history?.conflict == true }
        assertEquals(5, server.requests.size)
        assertTrue(server.requests.all { it.body == null && it.url.endsWith("${server.sample.chain.last().height}") ||
            it.body == null && it.url.contains("${server.sample.chain.last().height}?") })
        assertFalse(vm.current!!.ready)
        screen("conflict")
        server.unreachable = true
        tap("再次联网复核")
        state { !busy && current?.history?.review?.unavailable == 5 }
        assertTrue(vm.current!!.history.conflict)
        server.unreachable = false
        server.conflict = false
        tap("再次联网复核")
        state { !busy && current?.history?.review?.passed == true }
        assertFalse(vm.current!!.history.conflict)
        assertEquals(2, vm.current!!.history.review!!.matches)
        screen("review")
        closeSheet()
        label("保存凭证").assertDoesNotExist()
        icon("分享").assertDoesNotExist()
        icon("签名详情").performClick()
        label("认领这份誓言").assertDoesNotExist()
        tap("生成核对码")
        label("复制核对码").assertExists()
        closeSheet()
        assertEquals(15, server.requests.size)
    }

    @Test fun manageKeysAndChooseForOneDraftOnly() {
        label("我的密钥").performClick()
        screen("emptyKeys")
        tap("创建密钥")
        icon("密钥名称").performTextReplacement("工作")
        icon("密钥名称").performImeAction()
        tap("创建")
        state { panel == null && directory.profiles.size == 1 }
        val first = vm.directory.profiles.single().key
        assertEquals(first, vm.directory.preferred)
        icon("管理密钥，工作").performScrollTo().performClick()
        tap("核对密钥")
        state { !working && notice.contains("配对成功") }
        tap("修改名称")
        icon("密钥名称").performTextReplacement("生活")
        icon("密钥名称").performImeAction()
        tap("保存名称")
        state { panel == Panel.KEY_DETAIL && directory.profile(first)?.name == "生活" }
        closeSheet()
        icon("创建密钥").performClick()
        icon("密钥名称").performTextReplacement("备用")
        icon("密钥名称").performImeAction()
        tap("创建")
        state { panel == null && directory.profiles.size == 2 }
        val second = vm.directory.profiles.last().key
        icon("管理密钥，备用").performScrollTo().performClick()
        tap("设为默认密钥")
        state { directory.preferred == second }
        closeSheet()
        screen("keys")
        label("写誓言").performClick()
        icon("选择签名密钥").performScrollTo().performClick()
        icon("选择密钥，生活").performScrollTo().performClick()
        assertEquals(first, vm.draft.selected)
        write()
        confirm()
        label("使用「生活」签署").assertExists()
        sign()
        val vow = vm.current!!.vow
        assertEquals(first, vow.key)
        assertFalse(vow.doc.decode64().decodeStrict().contains("生活"))
        assertEquals(second, vm.directory.plan(vm.draft)?.key)
        screen("signedWithKey")
        icon("签名详情").performClick()
        tap("回应对方的核对码")
        label("认领这份誓言").assertDoesNotExist()
        val session = SignerCheck(vow)
        icon("对方发来的核对码").performScrollTo().performTextReplacement(session.request)
        fun openSigningAlert() {
            label("签名并生成回应码").assertIsEnabled().performScrollTo().assertIsDisplayed().performClick()
            state { alert?.title == "用这台设备签名回应？" }
            label("用这台设备签名回应？").assertIsDisplayed()
        }
        openSigningAlert()
        label("取消").performScrollTo().performClick()
        label("回应码已生成").assertDoesNotExist()
        openSigningAlert()
        label("确认签名").performScrollTo().performClick()
        settle()
        label("回应码已生成").assertExists()
        val response = ui.onNodeWithText("SYA1.", substring = true).fetchSemanticsNode()
            .config[SemanticsProperties.Text].single().text
        session.check(response)
        assertFalse(session.active)
        tap("回应对方的核对码")
        label("回应码已生成").assertDoesNotExist()
        label("认领这份誓言").assertExists()
        assertEquals(vow.doc, vm.current!!.vow.doc)
    }

    @Test fun blankTitleRestoresDefaultAndBadFieldsNeverReachSigning() {
        icon("誓言标题").performClick()
        icon("清空标题").performClick()
        icon("誓言正文").performClick()
        state { draft.title == DEFAULT_TITLE }
        icon("誓言正文").performTextReplacement("春".repeat(241))
        hideKeyboard()
        tap("核对誓言")
        label("超过 1 个字，最多 240 个字。").assertExists()
        assertNull(vm.panel)
        icon("誓言正文").performTextReplacement("我愿每年春天种一棵树。")
        icon("发誓人").performTextReplacement("签".repeat(21))
        hideKeyboard()
        tap("核对誓言")
        label("超过 1 个字，最多 20 个字。").assertExists()
        icon("发誓人").performTextReplacement("印章测试")
        icon("誓言标题").performTextReplacement("题".repeat(33))
        hideKeyboard()
        tap("核对誓言")
        label("超过 1 个字，最多 32 个字。").assertExists()
        assertNull(vm.panel)
        assertTrue(vm.records.isEmpty())
        assertTrue(server.requests.isEmpty())
        assertTrue(vm.directory.profiles.isEmpty())
        icon("清空标题").performClick()
        hideKeyboard()
        confirm()
        sign()
        assertEquals(DEFAULT_TITLE, vm.current!!.vow.title)
        assertEquals(DEFAULT_TITLE, vm.draft.title)
    }
}
