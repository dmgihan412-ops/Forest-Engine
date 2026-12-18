package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DesignCardBorder
import com.example.ui.theme.DesignCardInner
import com.example.ui.theme.DesignCardOuter
import com.example.ui.theme.TextOnDarkMuted

/**
 * Design & Development attribution card styled directly after the official reference layout.
 */
@Composable
fun DesignAndDevelopmentCard(
    modifier: Modifier = Modifier
) {
    Surface(
        color = DesignCardOuter,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, DesignCardBorder.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = DesignCardInner,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, DesignCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "DESIGN & DEVELOPMENT",
                        color = Color(0xFFD1FAE5),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "D. M. G. A. KUMARASEKARA",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "DEPUTY REGIONAL MANAGER (OPERATIONS) - COLOMBO REGION",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Text(
                text = "•• OFFICIAL STATE TIMBER CORPORATION DIGITAL INSPECTION SYSTEM ••",
                color = TextOnDarkMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
