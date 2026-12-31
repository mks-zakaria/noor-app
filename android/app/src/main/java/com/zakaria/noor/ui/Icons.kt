package com.zakaria.noor.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

/** The Material icon closest to the iOS symbol named in the exported texts. */
fun symbol(sf: String): ImageVector = when (sf) {
    "sunrise.fill" -> Icons.Default.WbTwilight
    "sun.max.fill", "sun.and.horizon.fill" -> Icons.Default.LightMode
    "moon.fill", "moon.stars.fill" -> Icons.Default.NightsStay
    "cloud.sun.fill" -> Icons.Default.WbCloudy
    "cloud.bolt.rain.fill" -> Icons.Default.Thunderstorm
    "drop.fill" -> Icons.Default.WaterDrop
    "shower.fill" -> Icons.Default.Shower
    "hand.raised.fill" -> Icons.Default.PanTool
    "hands.sparkles.fill", "hands.and.sparkles.fill" -> Icons.Default.VolunteerActivism
    "building.columns.fill" -> Icons.Default.Mosque
    "airplane" -> Icons.Default.Flight
    "fork.knife" -> Icons.Default.Restaurant
    "cross.case.fill" -> Icons.Default.MedicalServices
    "person.2.fill" -> Icons.Default.People
    "person.3.fill" -> Icons.Default.Groups
    "bubble.left.and.bubble.right.fill" -> Icons.Default.Forum
    "shield.lefthalf.filled" -> Icons.Default.Shield
    "signpost.right.fill" -> Icons.Default.Signpost
    "list.number" -> Icons.Default.FormatListNumbered
    "figure.stand" -> Icons.Default.Accessibility
    "party.popper.fill" -> Icons.Default.Celebration
    "star.fill" -> Icons.Default.Star
    else -> Icons.Default.AutoAwesome
}
