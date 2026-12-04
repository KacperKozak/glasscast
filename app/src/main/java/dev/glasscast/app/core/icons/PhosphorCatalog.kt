package dev.glasscast.app.core.icons

import androidx.compose.ui.graphics.vector.ImageVector
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.Airplane
import com.adamglin.phosphoricons.regular.Alarm
import com.adamglin.phosphoricons.regular.AppWindow
import com.adamglin.phosphoricons.regular.Bank
import com.adamglin.phosphoricons.regular.Barbell
import com.adamglin.phosphoricons.regular.BatteryCharging
import com.adamglin.phosphoricons.regular.Bell
import com.adamglin.phosphoricons.regular.Bicycle
import com.adamglin.phosphoricons.regular.Bluetooth
import com.adamglin.phosphoricons.regular.Book
import com.adamglin.phosphoricons.regular.Bookmark
import com.adamglin.phosphoricons.regular.Calculator
import com.adamglin.phosphoricons.regular.Calendar
import com.adamglin.phosphoricons.regular.Camera
import com.adamglin.phosphoricons.regular.Car
import com.adamglin.phosphoricons.regular.ChartLine
import com.adamglin.phosphoricons.regular.ChatCircle
import com.adamglin.phosphoricons.regular.Clock
import com.adamglin.phosphoricons.regular.Cloud
import com.adamglin.phosphoricons.regular.CloudSun
import com.adamglin.phosphoricons.regular.Code
import com.adamglin.phosphoricons.regular.Coffee
import com.adamglin.phosphoricons.regular.Compass
import com.adamglin.phosphoricons.regular.Cpu
import com.adamglin.phosphoricons.regular.CreditCard
import com.adamglin.phosphoricons.regular.EnvelopeSimple
import com.adamglin.phosphoricons.regular.FileText
import com.adamglin.phosphoricons.regular.FilmStrip
import com.adamglin.phosphoricons.regular.FirstAidKit
import com.adamglin.phosphoricons.regular.Flashlight
import com.adamglin.phosphoricons.regular.Folder
import com.adamglin.phosphoricons.regular.ForkKnife
import com.adamglin.phosphoricons.regular.GameController
import com.adamglin.phosphoricons.regular.Gear
import com.adamglin.phosphoricons.regular.GitBranch
import com.adamglin.phosphoricons.regular.Globe
import com.adamglin.phosphoricons.regular.GlobeHemisphereEast
import com.adamglin.phosphoricons.regular.Handshake
import com.adamglin.phosphoricons.regular.Headphones
import com.adamglin.phosphoricons.regular.Heart
import com.adamglin.phosphoricons.regular.House
import com.adamglin.phosphoricons.regular.Image
import com.adamglin.phosphoricons.regular.Leaf
import com.adamglin.phosphoricons.regular.Lightning
import com.adamglin.phosphoricons.regular.Lock
import com.adamglin.phosphoricons.regular.MapPin
import com.adamglin.phosphoricons.regular.Microphone
import com.adamglin.phosphoricons.regular.Moon
import com.adamglin.phosphoricons.regular.MusicNotes
import com.adamglin.phosphoricons.regular.Newspaper
import com.adamglin.phosphoricons.regular.Note
import com.adamglin.phosphoricons.regular.Package
import com.adamglin.phosphoricons.regular.PaintBrush
import com.adamglin.phosphoricons.regular.Palette
import com.adamglin.phosphoricons.regular.PencilSimple
import com.adamglin.phosphoricons.regular.Phone
import com.adamglin.phosphoricons.regular.Play
import com.adamglin.phosphoricons.regular.QrCode
import com.adamglin.phosphoricons.regular.Radio
import com.adamglin.phosphoricons.regular.Robot
import com.adamglin.phosphoricons.regular.Shield
import com.adamglin.phosphoricons.regular.ShoppingBag
import com.adamglin.phosphoricons.regular.Sparkle
import com.adamglin.phosphoricons.regular.SquaresFour
import com.adamglin.phosphoricons.regular.Star
import com.adamglin.phosphoricons.regular.Storefront
import com.adamglin.phosphoricons.regular.Student
import com.adamglin.phosphoricons.regular.Sun
import com.adamglin.phosphoricons.regular.TerminalWindow
import com.adamglin.phosphoricons.regular.Train
import com.adamglin.phosphoricons.regular.TShirt
import com.adamglin.phosphoricons.regular.Umbrella
import com.adamglin.phosphoricons.regular.Users
import com.adamglin.phosphoricons.regular.Video
import com.adamglin.phosphoricons.regular.Wallet
import com.adamglin.phosphoricons.regular.Waveform
import com.adamglin.phosphoricons.regular.WifiHigh
import com.adamglin.phosphoricons.regular.Wrench

data class PhosphorIcon(
    val id: String,
    val label: String,
    val keywords: String,
    val vector: ImageVector,
)

object PhosphorCatalog {
    val icons: List<PhosphorIcon> = listOf(
        PhosphorIcon("phone", "Phone", "dialer call telephone", PhosphorIcons.Regular.Phone),
        PhosphorIcon("chat", "Chat", "messages messaging text sms conversation", PhosphorIcons.Regular.ChatCircle),
        PhosphorIcon("camera", "Camera", "photo capture lens", PhosphorIcons.Regular.Camera),
        PhosphorIcon("globe", "Globe", "browser internet web chrome firefox safari", PhosphorIcons.Regular.Globe),
        PhosphorIcon("music", "Music notes", "audio songs spotify streaming", PhosphorIcons.Regular.MusicNotes),
        PhosphorIcon("calendar", "Calendar", "date week schedule event", PhosphorIcons.Regular.Calendar),
        PhosphorIcon("clock", "Clock", "time watch timer", PhosphorIcons.Regular.Clock),
        PhosphorIcon("folder", "Folder", "files documents directory", PhosphorIcons.Regular.Folder),
        PhosphorIcon("envelope", "Mail", "envelope email gmail outlook inbox", PhosphorIcons.Regular.EnvelopeSimple),
        PhosphorIcon("map_pin", "Map pin", "maps navigation location", PhosphorIcons.Regular.MapPin),
        PhosphorIcon("gear", "Settings", "gear preferences system", PhosphorIcons.Regular.Gear),
        PhosphorIcon("terminal", "Terminal", "shell cli console command", PhosphorIcons.Regular.TerminalWindow),
        PhosphorIcon("code", "Code", "developer programming brackets", PhosphorIcons.Regular.Code),
        PhosphorIcon("note", "Note", "memo keep sticky note", PhosphorIcons.Regular.Note),
        PhosphorIcon("compass", "Compass", "browser direction explore navigation", PhosphorIcons.Regular.Compass),
        PhosphorIcon("video", "Video", "movie film recording", PhosphorIcons.Regular.Video),
        PhosphorIcon("play", "Play", "youtube watch video media", PhosphorIcons.Regular.Play),
        PhosphorIcon("shopping_bag", "Shopping bag", "store retail purchase", PhosphorIcons.Regular.ShoppingBag),
        PhosphorIcon("wallet", "Wallet", "money payment finance", PhosphorIcons.Regular.Wallet),
        PhosphorIcon("heart", "Heart", "health favorite love", PhosphorIcons.Regular.Heart),
        PhosphorIcon("star", "Star", "favorite saved rating", PhosphorIcons.Regular.Star),
        PhosphorIcon("book", "Book", "reading library ebook", PhosphorIcons.Regular.Book),
        PhosphorIcon("cloud", "Cloud", "drive storage sync backup", PhosphorIcons.Regular.Cloud),
        PhosphorIcon("sparkle", "Sparkle", "magic ai assistant", PhosphorIcons.Regular.Sparkle),
        PhosphorIcon("calculator", "Calculator", "math arithmetic", PhosphorIcons.Regular.Calculator),
        PhosphorIcon("users", "Contacts", "people users address book", PhosphorIcons.Regular.Users),
        PhosphorIcon("alarm", "Alarm", "wake timer clock", PhosphorIcons.Regular.Alarm),
        PhosphorIcon("headphones", "Headphones", "audio podcast listening headset", PhosphorIcons.Regular.Headphones),
        PhosphorIcon("game_controller", "Game controller", "gaming joystick console", PhosphorIcons.Regular.GameController),
        PhosphorIcon("car", "Car", "drive auto automotive transport", PhosphorIcons.Regular.Car),
        PhosphorIcon("airplane", "Airplane", "flight travel transport", PhosphorIcons.Regular.Airplane),
        PhosphorIcon("house", "Home", "house launcher", PhosphorIcons.Regular.House),
        PhosphorIcon("lock", "Lock", "security privacy password", PhosphorIcons.Regular.Lock),
        PhosphorIcon("shield", "Shield", "security privacy protection", PhosphorIcons.Regular.Shield),
        PhosphorIcon("bell", "Bell", "notification reminder", PhosphorIcons.Regular.Bell),
        PhosphorIcon("image", "Gallery", "photos pictures album", PhosphorIcons.Regular.Image),
        PhosphorIcon("palette", "Palette", "art design color paint", PhosphorIcons.Regular.Palette),
        PhosphorIcon("wrench", "Wrench", "tools repair maintenance", PhosphorIcons.Regular.Wrench),
        PhosphorIcon("cpu", "CPU", "chip processor hardware", PhosphorIcons.Regular.Cpu),
        PhosphorIcon("git_branch", "Git branch", "developer programming version control", PhosphorIcons.Regular.GitBranch),
        PhosphorIcon("squares_four", "App grid", "apps squares tiles launcher", PhosphorIcons.Regular.SquaresFour),
        PhosphorIcon("app_window", "App window", "browser desktop application", PhosphorIcons.Regular.AppWindow),
        PhosphorIcon("file_text", "Document", "file text paper notes", PhosphorIcons.Regular.FileText),
        PhosphorIcon("microphone", "Microphone", "record voice sound", PhosphorIcons.Regular.Microphone),
        PhosphorIcon("film_strip", "Film strip", "movie video cinema", PhosphorIcons.Regular.FilmStrip),
        PhosphorIcon("radio", "Radio", "broadcast audio", PhosphorIcons.Regular.Radio),
        PhosphorIcon("waveform", "Waveform", "audio voice recording", PhosphorIcons.Regular.Waveform),
        PhosphorIcon("wifi_high", "Wi-Fi", "network wireless connection", PhosphorIcons.Regular.WifiHigh),
        PhosphorIcon("bluetooth", "Bluetooth", "wireless connection device", PhosphorIcons.Regular.Bluetooth),
        PhosphorIcon("battery_charging", "Charging", "power battery energy", PhosphorIcons.Regular.BatteryCharging),
        PhosphorIcon("lightning", "Lightning", "flash energy shortcut", PhosphorIcons.Regular.Lightning),
        PhosphorIcon("flashlight", "Flashlight", "torch light", PhosphorIcons.Regular.Flashlight),
        PhosphorIcon("sun", "Sun", "day weather brightness", PhosphorIcons.Regular.Sun),
        PhosphorIcon("moon", "Moon", "night weather sleep", PhosphorIcons.Regular.Moon),
        PhosphorIcon("cloud_sun", "Partly cloudy", "weather forecast", PhosphorIcons.Regular.CloudSun),
        PhosphorIcon("umbrella", "Umbrella", "weather rain", PhosphorIcons.Regular.Umbrella),
        PhosphorIcon("bicycle", "Bicycle", "cycle ride transport", PhosphorIcons.Regular.Bicycle),
        PhosphorIcon("train", "Train", "travel transit rail", PhosphorIcons.Regular.Train),
        PhosphorIcon("globe_hemisphere_east", "World map", "earth travel maps", PhosphorIcons.Regular.GlobeHemisphereEast),
        PhosphorIcon("storefront", "Storefront", "shop commerce", PhosphorIcons.Regular.Storefront),
        PhosphorIcon("credit_card", "Credit card", "bank payment money finance", PhosphorIcons.Regular.CreditCard),
        PhosphorIcon("chart_line", "Chart", "stocks graph analytics", PhosphorIcons.Regular.ChartLine),
        PhosphorIcon("bank", "Bank", "finance money savings", PhosphorIcons.Regular.Bank),
        PhosphorIcon("newspaper", "Newspaper", "news articles", PhosphorIcons.Regular.Newspaper),
        PhosphorIcon("bookmark", "Bookmark", "saved favorites reading", PhosphorIcons.Regular.Bookmark),
        PhosphorIcon("student", "Education", "school study graduation", PhosphorIcons.Regular.Student),
        PhosphorIcon("pencil_simple", "Pencil", "edit draw write", PhosphorIcons.Regular.PencilSimple),
        PhosphorIcon("paint_brush", "Paint brush", "art design drawing", PhosphorIcons.Regular.PaintBrush),
        PhosphorIcon("leaf", "Leaf", "nature garden plant", PhosphorIcons.Regular.Leaf),
        PhosphorIcon("barbell", "Barbell", "fitness exercise gym", PhosphorIcons.Regular.Barbell),
        PhosphorIcon("first_aid_kit", "First aid", "medicine health medical", PhosphorIcons.Regular.FirstAidKit),
        PhosphorIcon("coffee", "Coffee", "drink cafe food", PhosphorIcons.Regular.Coffee),
        PhosphorIcon("fork_knife", "Food", "restaurant dining meal", PhosphorIcons.Regular.ForkKnife),
        PhosphorIcon("package", "Package", "parcel delivery shipping", PhosphorIcons.Regular.Package),
        PhosphorIcon("t_shirt", "T-shirt", "clothes fashion", PhosphorIcons.Regular.TShirt),
        PhosphorIcon("qr_code", "QR code", "scan barcode", PhosphorIcons.Regular.QrCode),
        PhosphorIcon("handshake", "Handshake", "business work partnership", PhosphorIcons.Regular.Handshake),
        PhosphorIcon("robot", "Robot", "ai automation assistant", PhosphorIcons.Regular.Robot),
    )

    val all: List<PhosphorIcon> get() = icons

    private val byId = icons.associateBy { it.id }
    private val words = Regex("[^\\p{L}\\p{N}]+")

    operator fun get(id: String): PhosphorIcon? = byId[id]

    fun search(query: String): List<PhosphorIcon> {
        val terms = query.lowercase().split(words).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return icons

        return icons.filter { icon ->
            val searchable = "${icon.id} ${icon.label.lowercase()} ${icon.keywords}".replace('_', ' ')
            terms.all { term -> term in searchable }
        }
    }
}
