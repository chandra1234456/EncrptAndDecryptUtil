import update.*
import java.awt.*
import java.io.File
import java.util.concurrent.Executors
import javax.swing.*
import javax.swing.border.EmptyBorder

/**
 * Swing front-end of the auto-update system. All network work happens off the Event Dispatch Thread.
 * (Lives in the default package so it can reuse Theme / StyledButton / styledScrollPane.)
 */
object UpdateUi {
    private val config = UpdateConfig.load()
    private val state = UpdateState(config)
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "update-check").apply { isDaemon = true } }
    @Volatile private var dialogOpen = false

    /** Called once after the main window is shown. Silent unless an update exists. */
    fun checkOnStartup(frame: JFrame) {
        if (!config.enabled) { UpdateLog.log.info("Auto-update disabled (update URL not configured)"); return }
        if (!state.shouldCheck()) { UpdateLog.log.info("Skipping update check (checked recently / reminder snoozed)"); return }
        runCheck(frame, manual = false)
    }

    /** User-triggered check: ignores the throttle and always reports the result. */
    fun checkManually(frame: JFrame) {
        if (!config.enabled) {
            StyledDialog.show(frame, "Updates not configured",
                "No update server is configured. Set update.url in update.properties.", Theme.ACCENT_ORANGE, "!")
            return
        }
        state.clearSnooze()
        runCheck(frame, manual = true)
    }

    private fun runCheck(frame: JFrame, manual: Boolean) {
        executor.execute {
            val result = try { UpdateChecker(config).check() }
                         catch (t: Throwable) { CheckResult.Failed("Update check failed: ${t.message}") }
            if (result !is CheckResult.Failed) state.recordCheck()
            SwingUtilities.invokeLater {
                when (result) {
                    is CheckResult.Available -> if (!dialogOpen) UpdateDialog(frame, result.release, config, state).isVisible = true
                    is CheckResult.UpToDate  -> if (manual)
                        StyledDialog.show(frame, "You're up to date", "CryptoTool ${AppInfo.VERSION} is the latest version.", Theme.ACCENT_GREEN, "✓")
                    is CheckResult.Failed    -> if (manual)
                        StyledDialog.show(frame, "Update check failed", result.message, Theme.ACCENT_ORANGE, "!")
                }
            }
        }
    }

    fun markOpen(open: Boolean) { dialogOpen = open }
}

class UpdateDialog(
    private val owner: JFrame,
    private val release: ReleaseInfo,
    private val config: UpdateConfig,
    private val state: UpdateState
) : JDialog(owner, "Update available", true) {

    private val accent = Theme.ACCENT_CYAN
    private val statusLabel = JLabel(" ").apply { font = Theme.FONT_LABEL; foreground = Theme.TEXT_SECONDARY }
    private val progressBar = JProgressBar(0, 100).apply {
        isStringPainted = true; isVisible = false
        foreground = Theme.ACCENT_CYAN; background = Theme.BG_INPUT
        border = RoundedBorder(6, Theme.BORDER_SUBTLE)
        font = Theme.FONT_LABEL
        preferredSize = Dimension(10, 24)
    }
    private val laterBtn  = StyledButton("Remind Me Later", Theme.TEXT_SECONDARY).apply { preferredSize = Dimension(150, 34) }
    private val updateBtn = StyledButton("Update Now", Theme.ACCENT_GREEN).apply { preferredSize = Dimension(130, 34) }

    @Volatile private var cancelled = false
    private var worker: SwingWorker<File, LongArray>? = null

    init {
        isUndecorated = true
        iconImages = owner.iconImages
        defaultCloseOperation = DO_NOTHING_ON_CLOSE
        UpdateUi.markOpen(true)

        fun versionChip(caption: String, value: String, color: Color) = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS); isOpaque = false
            add(JLabel(caption).apply { font = Theme.FONT_LABEL; foreground = Theme.TEXT_SECONDARY })
            add(JLabel(value).apply { font = Font("Segoe UI", Font.BOLD, 20); foreground = color })
        }

        val header = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            add(JLabel("⬆").apply { font = Font("Segoe UI", Font.BOLD, 22); foreground = accent })
            add(JLabel("   Update available").apply { font = Font("Segoe UI", Font.BOLD, 17); foreground = Theme.TEXT_PRIMARY })
        }
        val versions = JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply {
            isOpaque = false
            add(versionChip("CURRENT VERSION", AppInfo.VERSION, Theme.TEXT_SECONDARY))
            add(JLabel("   →   ").apply { font = Font("Segoe UI", Font.BOLD, 18); foreground = Theme.TEXT_SECONDARY })
            add(versionChip("LATEST VERSION", release.version.toString(), Theme.ACCENT_GREEN))
        }
        val notes = JTextArea(release.notes).apply {
            isEditable = false; lineWrap = true; wrapStyleWord = true
            background = Theme.BG_INPUT; foreground = Theme.TEXT_MONO
            font = Theme.FONT_UI.deriveFont(13f); border = EmptyBorder(10, 12, 10, 12)
            caretPosition = 0
        }
        val notesPane = styledScrollPane(notes, accent).apply { preferredSize = Dimension(460, 150) }

        val buttons = JPanel(FlowLayout(FlowLayout.RIGHT, 10, 0)).apply { isOpaque = false; add(laterBtn); add(updateBtn) }

        val column = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS); isOpaque = false
            fun left(c: JComponent) = c.apply { alignmentX = Component.LEFT_ALIGNMENT }
            add(left(header)); add(Box.createRigidArea(Dimension(0, 14)))
            add(left(versions)); add(Box.createRigidArea(Dimension(0, 16)))
            add(left(sectionLabel("WHAT'S NEW", accent))); add(Box.createRigidArea(Dimension(0, 6)))
            add(left(notesPane)); add(Box.createRigidArea(Dimension(0, 14)))
            add(left(progressBar)); add(Box.createRigidArea(Dimension(0, 4)))
            add(left(statusLabel)); add(Box.createRigidArea(Dimension(0, 10)))
            add(left(buttons))
        }
        contentPane = JPanel(BorderLayout()).apply {
            background = Theme.BG_PANEL
            border = BorderFactory.createCompoundBorder(RoundedBorder(0, accent, 1.5f), EmptyBorder(8, 16, 12, 16))
            add(column, BorderLayout.CENTER)
        }

        laterBtn.addActionListener { onLater() }
        updateBtn.addActionListener { startUpdate() }
        rootPane.registerKeyboardAction({ if (worker == null) onLater() },
            KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW)
        addWindowListener(object : java.awt.event.WindowAdapter() {
            override fun windowClosed(e: java.awt.event.WindowEvent) { UpdateUi.markOpen(false) }
        })

        pack()
        setLocationRelativeTo(owner)
    }

    private fun onLater() {
        if (worker != null) {            // download running: cancel it
            cancelled = true; statusLabel.text = "Cancelling…"; return
        }
        state.remindLater()
        UpdateLog.log.info("User postponed update to ${release.version}")
        dispose()
    }

    private fun setStatus(text: String, color: Color) { statusLabel.text = text; statusLabel.foreground = color }

    private fun startUpdate() {
        cancelled = false
        updateBtn.isEnabled = false
        laterBtn.text = "Cancel"
        progressBar.isVisible = true
        progressBar.isIndeterminate = true
        setStatus("Connecting…", Theme.TEXT_SECONDARY)
        pack()

        worker = object : SwingWorker<File, LongArray>() {
            override fun doInBackground(): File =
                UpdateDownloader(config).download(
                    release,
                    onProgress = { done, total -> publish(longArrayOf(done, total)) },
                    isCancelled = { cancelled }
                )

            override fun process(chunks: List<LongArray>) {
                val (done, total) = chunks.last()
                if (total > 0) {
                    progressBar.isIndeterminate = false
                    progressBar.value = (done * 100 / total).toInt()
                    progressBar.string = "${progressBar.value}%   (${mb(done)} / ${mb(total)} MB)"
                } else progressBar.string = "${mb(done)} MB"
                setStatus("Downloading update…", Theme.TEXT_SECONDARY)
            }

            override fun done() {
                worker = null
                try {
                    val msi = get()
                    progressBar.isIndeterminate = false; progressBar.value = 100
                    setStatus("Verified ✓  Closing CryptoTool to install…", Theme.ACCENT_GREEN)
                    UpdateInstaller.launch(msi)
                    // installer script waits for this process to exit
                    Timer(600) { owner.dispose(); System.exit(0) }.apply { isRepeats = false; start() }
                } catch (e: Exception) {
                    val cause = e.cause ?: e
                    val msg = (cause as? UpdateException)?.message ?: "Update failed: ${cause.message}"
                    UpdateLog.log.log(java.util.logging.Level.WARNING, "Update failed", cause)
                    progressBar.isVisible = false
                    setStatus(msg, Theme.ACCENT_ORANGE)
                    updateBtn.text = "Retry"; updateBtn.isEnabled = true
                    laterBtn.text = "Remind Me Later"
                    pack()
                }
            }
        }.also { it.execute() }
    }

    private fun mb(bytes: Long) = "%.1f".format(bytes / 1_048_576.0)
}
