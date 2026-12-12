package br.com.reisdacacheta

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Felt = Color(0xFF092D25)
private val Gold = Color(0xFFE4B84F)
private val Cream = Color(0xFFFFF4D6)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Gold, onPrimary = Felt, background = Felt,
                surface = Color(0xFF123D32), onSurface = Cream
            )) { HomeScreen() }
        }
    }
}

@Composable
private fun HomeScreen() {
    Surface(modifier = Modifier.fillMaxSize(), color = Felt) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("♛", color = Gold, fontSize = 64.sp)
            Text("REIS DA CACHETA", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text("A mesa é sua.", color = Cream, fontSize = 16.sp)
            Spacer(Modifier.height(36.dp))
            Button(
                onClick = { },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Felt)
            ) { Text("JOGAR", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5143), contentColor = Cream)
            ) { Text("ENTRAR EM UMA MESA") }
            Spacer(Modifier.height(28.dp))
            Text("Versão inicial de desenvolvimento", color = Cream.copy(alpha = 0.65f), fontSize = 12.sp)
        }
    }
}
