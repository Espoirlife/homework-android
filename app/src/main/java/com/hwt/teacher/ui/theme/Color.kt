package com.hwt.teacher.ui.theme

import androidx.compose.ui.graphics.Color

// 种子色：靛蓝 #4F46E5，按 Material You TonalSpot 色调算法生成，背景色按 Bettbox toNeutralSurfaces 压低彩度
val SeedIndigo = Color(0xFF4F46E5)

// ---------- 浅色 ----------
val LPrimary = Color(0xFF5754A8)
val LOnPrimary = Color(0xFFFFFFFF)
val LPrimaryContainer = Color(0xFFE2DFFF)
val LOnPrimaryContainer = Color(0xFF100563)
val LSecondaryContainer = Color(0xFFE3E0F9)
val LOnSecondaryContainer = Color(0xFF1A1A2C)
val LTertiaryContainer = Color(0xFFFFD8EA)

val LPage = Color(0xFFF0ECF0)            // pageColor = surfaceContainer（低饱和灰底）
val LCard = Color(0xFFFEFCFC)            // cardColor = lerp(surface, surfaceLowest, 0.5)
val LSurface = Color(0xFFFDF8F9)
val LSurfaceContainerLow = Color(0xFFF6F2F6)
val LSurfaceContainerLowest = Color(0xFFFFFFFF)
val LSurfaceContainerHigh = Color(0xFFEBE7EA)
val LSurfaceContainerHighest = Color(0xFFE5E1E5)
val LOnSurface = Color(0xFF1C1B1E)
val LOnSurfaceVariant = Color(0xFF484649)
val LOutline = Color(0xFF787680)
val LOutlineVariant = Color(0xFFC9C5CA)

// ---------- 深色 ----------
val DPrimary = Color(0xFFC3C0FF)
val DOnPrimary = Color(0xFF272377)
val DPrimaryContainer = Color(0xFF3F3C8F)
val DOnPrimaryContainer = Color(0xFFE2DFFF)
val DSecondaryContainer = Color(0xFF464559)
val DOnSecondaryContainer = Color(0xFFE3E0F9)
val DTertiaryContainer = Color(0xFF603C50)

val DPage = Color(0xFF131316)            // 深色 pageColor = surface
val DCard = Color(0xFF2A292C)            // 深色 cardColor = surfaceContainerHigh（更亮的灰浮起）
val DSurface = Color(0xFF131316)
val DSurfaceContainerLow = Color(0xFF1C1B1E)
val DSurfaceContainerLowest = Color(0xFF0E0E11)
val DSurfaceContainerHigh = Color(0xFF2A292C)
val DSurfaceContainerHighest = Color(0xFF353437)
val DOnSurface = Color(0xFFE5E1E5)
val DOnSurfaceVariant = Color(0xFFC9C6C9)
val DOutline = Color(0xFF928F99)
val DOutlineVariant = Color(0xFF48464A)

// ---------- 语义状态色（作业状态专用，不随主色变动） ----------
val OkLight = Color(0xFF1B7D45)
val OkBgLight = Color(0x1A1B7D45)
val MissLight = Color(0xFFBA1A1A)
val MissBgLight = Color(0x1ABA1A1A)
val PartLight = Color(0xFFA06100)
val PartBgLight = Color(0x1AA06100)
val PendLight = Color(0xFF1D5FA8)
val PendBgLight = Color(0x1A1D5FA8)

val OkDark = Color(0xFF7BD8A1)
val OkBgDark = Color(0x247BD8A1)
val MissDark = Color(0xFFFFB4AB)
val MissBgDark = Color(0x24FFB4AB)
val PartDark = Color(0xFFFFB95C)
val PartBgDark = Color(0x24FFB95C)
val PendDark = Color(0xFFAACBFF)
val PendBgDark = Color(0x24AACBFF)
