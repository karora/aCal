/*
 * Copyright (C) 2026 Andrew McMillan
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 *
 */

package org.davical.acal.activity;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.LinkMovementMethod;
import android.text.style.URLSpan;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import org.davical.acal.R;

/**
 * Shows where something is, with any links in it (such as to an online
 * meeting) opening in the app which handles them, and the rest of it being
 * what is looked for on a map.
 */
final class LocationLinks {

	private static final String TAG = "aCal LocationLinks";

	/**
	 * Either a URL with its scheme (group 1), or a web address without one: a
	 * host starting "www.", or a lower case host followed by a path, as in
	 * "meet.google.com/abc-defg-hij".
	 */
	private static final Pattern LINK = Pattern.compile(
			"(?<![\\w@/.+-])(?:"
			+ "((?i:[a-z][a-z0-9+.-]*://|(?:tel|sips?|mailto|xmpp|geo):))[^\\s<>\"]+"
			+ "|(?i:www\\.)[^\\s<>\"/]+\\.[^\\s<>\"]+"
			+ "|(?:[a-z0-9-]+\\.)+[a-z]{2,}/[^\\s<>\"]+"
			+ ")");

	/**
	 * Schemes for things on this device, or which run something.  A location
	 * can come from anyone who sends an invitation, so these are never links.
	 */
	private static final Set<String> NEVER_LINKS = new HashSet<String>(Arrays.asList(
			"file", "content", "android.resource", "android-app", "intent", "javascript", "data"));

	/**
	 * The servers whose links the Jitsi Meet app handles.  It does not ask
	 * Android to verify them (it has no android:autoVerify), so since Android
	 * 12 their https links open in a browser even when it is installed, unless
	 * the user has changed that in the system settings.  Its own scheme needs
	 * no verifying.
	 */
	private static final Set<String> JITSI_SERVERS = new HashSet<String>(Arrays.asList(
			"meet.jit.si", "beta.meet.jit.si", "alpha.jitsi.net"));

	/** Both the scheme and the package name of the Jitsi Meet app. */
	private static final String JITSI = "org.jitsi.meet";

	private LocationLinks() {}

	/**
	 * Show a location.
	 * @param textView Where to show it
	 * @param mapButton The button to find it on a map, hidden if there is nothing to find
	 * @param location The location, which must not be null
	 */
	static void show(TextView textView, View mapButton, String location) {
		SpannableString text = withLinks(location);
		textView.setText(text);
		// Only when needed, because it also makes the text focusable
		if ( text.getSpans(0, text.length(), URLSpan.class).length > 0 )
			textView.setMovementMethod(LinkMovementMethod.getInstance());

		final String place = placeIn(text);
		if ( place.isEmpty() ) {
			mapButton.setVisibility(View.GONE);
			mapButton.setOnClickListener(null);
		}
		else {
			mapButton.setVisibility(View.VISIBLE);
			mapButton.setOnClickListener(v -> open(v.getContext(), mapIntent(place)));
		}
	}

	/** The location, with a span on each link in it. */
	static SpannableString withLinks(String location) {
		SpannableString text = new SpannableString(location);
		Matcher m = LINK.matcher(location);
		while ( m.find() ) {
			String prefix = m.group(1);
			int end = trimmedEnd(location, m.start(), m.end());
			String url = location.substring(m.start(), end);
			if ( prefix == null ) {
				url = "https://" + url;
			}
			else {
				String scheme = prefix.substring(0, prefix.indexOf(':')).toLowerCase(Locale.ROOT);
				if ( end <= m.end(1) || NEVER_LINKS.contains(scheme) ) continue;
			}
			text.setSpan(new LinkSpan(url), m.start(), end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		}
		return text;
	}

	/** What is left of a location without its links, or "" if that does not name anywhere. */
	static String placeIn(Spanned text) {
		StringBuilder place = new StringBuilder(text);
		for ( URLSpan link : text.getSpans(0, text.length(), URLSpan.class) ) {
			// Blanked rather than removed, so the positions of the others still apply
			for ( int i = text.getSpanStart(link); i < text.getSpanEnd(link); i++ ) place.setCharAt(i, ' ');
		}
		String result = place.toString();
		if ( result.codePoints().noneMatch(Character::isLetterOrDigit) ) return "";
		if ( result.contentEquals(text) ) return result.trim();
		// Tidy up the punctuation that was around the links
		return result.replaceAll("[(<\\[\"]\\s*[)>\\]\"]", " ")
				.replaceAll("\\s+", " ")
				.replaceAll("^[\\s,;:|/-]+|[\\s,;:|/-]+$", "");
	}

	/** Leave out punctuation which follows a link, and a closing bracket that was opened before it. */
	private static int trimmedEnd(String s, int start, int end) {
		while ( end > start ) {
			char last = s.charAt(end - 1);
			boolean trim = ".,;:!?'|".indexOf(last) >= 0
					|| (last == ')' && isUnopened(s, start, end, '(', ')'))
					|| (last == ']' && isUnopened(s, start, end, '[', ']'));
			if ( !trim ) break;
			end--;
		}
		return end;
	}

	private static boolean isUnopened(String s, int start, int end, char open, char close) {
		int depth = 0;
		for ( int i = start; i < end; i++ ) {
			if ( s.charAt(i) == open ) depth++;
			else if ( s.charAt(i) == close ) depth--;
		}
		return depth < 0;
	}

	/**
	 * To open a link in whichever app handles it.  It is BROWSABLE so that it
	 * only reaches activities which expect links from untrusted places.
	 */
	static Intent linkIntent(String url) {
		// Android matches schemes by case, and apps declare them in lower case
		return new Intent(Intent.ACTION_VIEW, Uri.parse(url).normalizeScheme())
				.addCategory(Intent.CATEGORY_BROWSABLE);
	}

	/**
	 * To open a web link in an app which Android would not choose for it.
	 * @return null if there is no such app for this link
	 */
	static Intent appIntent(String url) {
		Uri uri = Uri.parse(url).normalizeScheme();
		// All of the authority, so that nothing can be hidden in a user name or port
		String server = uri.getAuthority();
		if ( server == null || !JITSI_SERVERS.contains(server.toLowerCase(Locale.ROOT)) ) return null;
		if ( !"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme()) ) return null;

		// Only to Jitsi, because any app can claim its scheme and the link may let anyone into the meeting
		return new Intent(Intent.ACTION_VIEW, uri.buildUpon().scheme(JITSI).build())
				.addCategory(Intent.CATEGORY_BROWSABLE)
				.setPackage(JITSI);
	}

	static Intent mapIntent(String place) {
		return new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place)));
	}

	private static void openLink(Context context, String url) {
		Intent app = appIntent(url);
		if ( app != null ) {
			// Tried rather than looked for, which would need <queries> in the manifest
			try {
				context.startActivity(app);
				return;
			}
			catch ( ActivityNotFoundException | SecurityException e ) {
				Log.i(TAG, app.getPackage() + " could not open its link: " + e.getClass().getSimpleName());
			}
		}
		open(context, linkIntent(url));
	}

	private static void open(Context context, Intent intent) {
		try {
			context.startActivity(intent);
		}
		catch ( ActivityNotFoundException | SecurityException e ) {
			// The URL is left out of the log because it may let anyone into the meeting
			Log.w(TAG, "Nothing could open a '" + intent.getScheme() + "' link: " + e.getClass().getSimpleName());
			Toast.makeText(context, R.string.NoAppToOpenLocation, Toast.LENGTH_LONG).show();
		}
	}

	private static class LinkSpan extends URLSpan {
		LinkSpan(String url) {
			super(url);
		}

		@Override
		public void onClick(View widget) {
			openLink(widget.getContext(), getURL());
		}
	}
}
