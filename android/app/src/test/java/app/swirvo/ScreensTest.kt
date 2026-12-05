package app.swirvo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import app.swirvo.core.Group
import app.swirvo.core.ToolId
import app.swirvo.ui.AppModel
import app.swirvo.ui.Screen
import app.swirvo.ui.SwirvoRoot
import app.swirvo.ui.theme.SwirvoTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the main screens to PNGs (build/outputs/roborazzi) so the layout can be checked
 * without a phone: `./gradlew recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var model: AppModel

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<SwirvoApp>()
        app.library.dir.listFiles()?.forEach { it.delete() }
        model = AppModel(app)
    }

    private fun addSamples() {
        val dir = model.library.dir
        listOf("Rent agreement.pdf", "Electricity bill March.pdf", "Project notes.docx", "Budget 2027.xlsx", "Receipt.jpg")
            .forEachIndexed { i, name ->
                File(dir, name).apply {
                    writeText("sample $i")
                    setLastModified(System.currentTimeMillis() - i * 3_600_000L * 7)
                }
            }
        model.library.refresh()
    }

    private fun shoot(name: String) {
        compose.setContent { SwirvoTheme { SwirvoRoot(model) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test
    fun homeEmpty() = shoot("01-home-empty")

    @Test
    fun homeFiles() {
        addSamples()
        shoot("02-home-files")
    }

    @Test
    fun tools() {
        model.homeTab = 1
        shoot("03-tools")
    }

    @Test
    fun toolsToTheEnd() {
        model.homeTab = 1
        compose.setContent { SwirvoTheme { SwirvoRoot(model) } }
        // The last screenful has a section header and tools on it together: two rows with
        // the same key crash right here.
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(Group.entries.size + ToolId.entries.size - 1)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/03b-tools-end.png")
    }

    @Test
    fun compress() {
        addSamples()
        model.openTool(ToolId.COMPRESS, listOf(File(model.library.dir, "Rent agreement.pdf")))
        shoot("04-compress")
    }

    @Test
    fun protect() {
        model.openTool(ToolId.PROTECT)
        shoot("05-protect")
    }

    @Test
    fun settings() {
        model.open(Screen.Settings)
        shoot("06-settings")
    }

    @Test
    fun text() {
        model.open(Screen.Text(R.string.t_text, "INVOICE 2041\nDate: 4 December 2026\nTotal due: 18,450.00\n\nThank you for your business."))
        shoot("07-text")
    }

    @Test
    @Config(qualifiers = "+night")
    fun homeFilesDark() {
        addSamples()
        shoot("08-home-files-dark")
    }

    @Test
    @Config(qualifiers = "+hi")
    fun homeHindi() {
        addSamples()
        shoot("09-home-hi")
    }

    @Test
    @Config(qualifiers = "+ar")
    fun toolsArabic() {
        model.homeTab = 1
        shoot("10-tools-ar")
    }

    @Test
    fun sign() {
        addSamples()
        model.open(Screen.Sign(File(model.library.dir, "Rent agreement.pdf").path))
        shoot("11-sign")
    }

    @Test
    fun documentWithoutPreview() {
        addSamples()
        model.open(Screen.Document(File(model.library.dir, "Project notes.docx").path))
        shoot("12-document-docx")
    }

    @Test
    @Config(qualifiers = "+ta")
    fun compressTamil() {
        addSamples()
        model.openTool(ToolId.COMPRESS, listOf(File(model.library.dir, "Rent agreement.pdf")))
        shoot("13-compress-ta")
    }

    @Test
    @Config(qualifiers = "+ja")
    fun settingsJapanese() {
        model.open(Screen.Settings)
        shoot("14-settings-ja")
    }
}
