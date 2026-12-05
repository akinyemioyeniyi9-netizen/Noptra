package com.skime.pro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Stage() } }
    }
}

@Composable
fun Stage() {
    val dark = isSystemInDarkTheme()
    Column(
        Modifier.fillMaxSize().background(Tokens.bgBase(dark)).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(Tokens.phoneMargin),
        verticalArrangement = Arrangement.spacedBy(Tokens.space24)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Tokens.space12)) {
            Aperture(dark)
            Text(stringResource(R.string.app_name), color = Tokens.textPrimary(dark), fontSize = Tokens.typeHeadline, fontWeight = FontWeight.SemiBold)
        }
        Text(stringResource(R.string.stage_title), Modifier.semantics { heading() }, color = Tokens.textPrimary(dark), fontSize = Tokens.typeTitle1, fontWeight = FontWeight.SemiBold)
        Column(Modifier.fillMaxWidth().background(Tokens.bgRaised(dark), RoundedCornerShape(Tokens.radiusCard)).padding(Tokens.space24),
            verticalArrangement = Arrangement.spacedBy(Tokens.space12)) {
            Text(stringResource(R.string.stage_empty), color = Tokens.textPrimary(dark), fontSize = Tokens.typeTitle2, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.tagline), color = Tokens.textSecondary(dark), fontSize = Tokens.typeBody)
        }
    }
}

@Composable
private fun Aperture(dark: Boolean) {
    val colours = listOf(Tokens.accentPrimary(dark), Tokens.accentPro(dark), Tokens.accentWarm(dark))
    Canvas(Modifier.size(Tokens.space40)) {
        repeat(6) { blade ->
            rotate(blade * 60f) {
                rotate(32f, Offset(center.x, center.y - size.height * .2f)) {
                    drawOval(colours[blade % 3], Offset(center.x - size.width * .1f, size.height * .05f), Size(size.width * .2f, size.height * .5f))
                }
            }
        }
        drawCircle(Tokens.metalTitanium(dark), radius = size.minDimension * .49f, style = Stroke(width = 1f))
    }
}
