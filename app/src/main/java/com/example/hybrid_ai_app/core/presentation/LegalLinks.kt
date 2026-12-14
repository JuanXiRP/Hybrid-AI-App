package com.example.hybrid_ai_app.core.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import com.example.hybrid_ai_app.BuildConfig
import com.example.hybrid_ai_app.R

/**
 * Where the legal pages live: GitHub Pages, served from this repository's `docs/legal` folder.
 * Open them with `LocalUriHandler.current.openUri(url)`.
 */
object LegalLinks {
    private const val BASE = "https://juanxirp.github.io/Hybrid-AI-App/legal"

    const val PRIVACY_URL = "$BASE/privacy.html"
    const val TERMS_URL = "$BASE/terms.html"

    /** The URL Play Console asks for in its account-deletion form. */
    const val ACCOUNT_DELETION_URL = "$BASE/delete-account.html"

    /** Google Play's own page for cancelling or changing a subscription. */
    const val MANAGE_SUBSCRIPTIONS_URL =
        "https://play.google.com/store/account/subscriptions?package=${BuildConfig.APPLICATION_ID}"
}

/** "By continuing you agree to the Terms and the Privacy policy", with both names linked. */
@Composable
fun LegalNotice(modifier: Modifier = Modifier) {
    val terms = stringResource(id = R.string.legal_terms)
    val privacy = stringResource(id = R.string.legal_privacy)
    val full = stringResource(id = R.string.auth_legal_notice, terms, privacy)
    val linkStyle = TextLinkStyles(
        style = SpanStyle(
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        ),
    )

    val text = buildAnnotatedString {
        append(full)
        listOf(terms to LegalLinks.TERMS_URL, privacy to LegalLinks.PRIVACY_URL).forEach { (label, url) ->
            val start = full.indexOf(label)
            if (start >= 0) {
                addLink(LinkAnnotation.Url(url, linkStyle), start, start + label.length)
            }
        }
    }

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

/** The paywall's small row: Terms · Privacy · Manage subscription. */
@Composable
fun PaywallLegalRow(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { uriHandler.openUri(LegalLinks.TERMS_URL) }) {
            Text(text = stringResource(id = R.string.legal_terms), style = MaterialTheme.typography.labelSmall)
        }
        Text(text = "·", style = MaterialTheme.typography.labelSmall)
        TextButton(onClick = { uriHandler.openUri(LegalLinks.PRIVACY_URL) }) {
            Text(text = stringResource(id = R.string.legal_privacy), style = MaterialTheme.typography.labelSmall)
        }
        Text(text = "·", style = MaterialTheme.typography.labelSmall)
        TextButton(onClick = { uriHandler.openUri(LegalLinks.MANAGE_SUBSCRIPTIONS_URL) }) {
            Text(text = stringResource(id = R.string.legal_manage_subscription), style = MaterialTheme.typography.labelSmall)
        }
    }
}
