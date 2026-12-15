package ie.equalit.ceno.ui.browser

import android.R.attr.onClick
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ie.equalit.ceno.R

@Composable
fun ErrorPageScreen(
    siteName: String,
    isLoading: Boolean = false,
    onClickTryAgain: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        Image(
            painterResource(R.drawable.mozac_ic_lock),
            "",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(50.dp)
                .background(colorResource(R.color.accent), CircleShape)
                .padding(12.dp)
        )
        Spacer(Modifier.size(16.dp))
        Text(
            stringResource(R.string.didn_t_open, siteName),
            style = MaterialTheme.typography.titleLarge
        )

        Spacer(Modifier.size(16.dp))
        Text(stringResource(R.string.it_may_be_blocked_where_you_are_ceno_can_try_to_reach_it_for_you_through_the_ceno_network))

        Spacer(Modifier.weight(1f))
        if (isLoading || LocalInspectionMode.current) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth(),
                color = colorResource(R.color.accent)
            )
        }
        Button(
            onClick = onClickTryAgain,
            colors = ButtonDefaults.buttonColors(
                containerColor = colorResource(R.color.accent)
            ),
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        ) {
            Text(stringResource(
                R.string.try_again_now),
                color = if (isLoading) MaterialTheme.colorScheme.onSecondary
                else colorResource(R.color.primary_text_light_theme)
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ErrorPageScreen_preview() {
    MaterialTheme {
        ErrorPageScreen(
            siteName = "dcomms.com"
        ){}
    }
}
