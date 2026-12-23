package com.tabpad.midi.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.tabpad.core.AppTheme
import com.tabpad.core.BankId

object TabPadColors {
    var BgBlack = Color(0xFF000000)
    var PanelDark = Color(0xFF0B0B0E)
    var ControlDark = Color(0xFF0E0E11)
    var CardDark = Color(0xFF101014)
    val ActiveTabBg = Color(0xFF1B1B20)
    var BorderDark = Color(0xFF26262C)
    var BorderControl = Color(0xFF2A2A31)
    val DividerDark = Color(0xFF1F1F24)
    val TextPrimary = Color(0xFFECECF1)
    val TextSecondary = Color(0xFFD2D2DC)
    val TextMuted = Color(0xFFA8A8B6)

    val GreenAccent = Color(0xFF34E87A)
    val GreenBg = Color(0xFF08160E)
    val GreenBorder = Color(0xFF1F5A36)

    val AmberAccent = Color(0xFFFFB020)
    val AmberBg = Color(0xFF241A08)

    val BlueAccent = Color(0xFF4096FF)
    val BlueText = Color(0xFF7DB8FF)
    val BlueBg = Color(0xFF0A1626)

    val RedAccent = Color(0xFFFF5A50)
    val RedBank = Color(0xFFFF453A)
    val PanicText = Color(0xFFFF6B61)
    val PanicBorder = Color(0xFF7A2A26)
    val PanicBg = Color(0xFF160807)

    val TealAccent = Color(0xFF20C9A8)
    val GreyAccent = Color(0xFF7D7D8C)

    var bgArgb: Int = 0xFF000000.toInt()
    var panelArgb: Int = 0xFF0B0B0E.toInt()
    var controlArgb: Int = 0xFF0E0E11.toInt()
    var borderArgb: Int = 0xFF26262C.toInt()

    fun applyTheme(theme: AppTheme) {
        bgArgb = theme.backgroundArgb.toInt()
        panelArgb = theme.panelArgb.toInt()
        controlArgb = theme.controlArgb.toInt()
        borderArgb = theme.borderArgb.toInt()
        BgBlack = Color(theme.backgroundArgb)
        PanelDark = Color(theme.panelArgb)
        ControlDark = Color(theme.controlArgb)
        CardDark = Color(theme.panelArgb)
        BorderDark = Color(theme.borderArgb)
        BorderControl = Color(theme.borderArgb)
    }

    fun bankAccent(bank: BankId): Color = Color(bank.accentArgb)
}

fun buildDarkColorScheme(theme: AppTheme) = darkColorScheme(
    background = Color(theme.backgroundArgb),
    surface = Color(theme.panelArgb),
    surfaceVariant = Color(theme.controlArgb),
    onBackground = TabPadColors.TextPrimary,
    onSurface = TabPadColors.TextPrimary
)
