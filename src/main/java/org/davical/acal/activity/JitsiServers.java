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

import java.net.IDN;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.preference.EditTextPreference;
import androidx.preference.PreferenceManager;

import org.davical.acal.R;

/**
 * The servers whose links are for the Jitsi Meet app: the ones it knows about
 * itself, and any the user has added in the settings.
 */
final class JitsiServers {

	/**
	 * The servers the Jitsi Meet app has in its manifest.  It does not ask
	 * Android to verify them (it has no android:autoVerify), so since Android
	 * 12 their https links open in a browser even when it is installed, unless
	 * the user has changed that in the system settings.
	 */
	private static final Set<String> KNOWN = Collections.unmodifiableSet(new LinkedHashSet<String>(
			Arrays.asList("meet.jit.si", "beta.meet.jit.si", "alpha.jitsi.net")));

	/** A server, or a link to something on it, of which only the server (group 1) matters. */
	private static final Pattern ENTRY = Pattern.compile("(?:(?i:https?)://)?([^/?#]+)(?:[/?#].*)?");

	/** A full host name, with a port if it needs one. */
	private static final Pattern SERVER = Pattern.compile(
			"(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?::[0-9]{1,5})?");

	private JitsiServers() {}

	/** Whether links to this server (the authority of a URL) are for the Jitsi Meet app. */
	static boolean includes(Context context, String authority) {
		String server = normalise(authority);
		if ( server == null ) return false;
		return KNOWN.contains(server) || added(context).contains(server);
	}

	private static Set<String> added(Context context) {
		String saved = PreferenceManager.getDefaultSharedPreferences(context)
				.getString(context.getString(R.string.prefJitsiServers), "");
		try {
			return parse(saved);
		}
		catch ( IllegalArgumentException e ) {
			// Only what parses is ever saved
			return Collections.emptySet();
		}
	}

	/**
	 * The servers in what the user entered, separated by spaces, commas or new lines.
	 * @throws IllegalArgumentException if any of them is not a server, with that one as its message
	 */
	static Set<String> parse(String entered) {
		Set<String> servers = new LinkedHashSet<String>();
		for ( String entry : entered.split("[\\s,;]+") ) {
			if ( entry.isEmpty() ) continue;
			Matcher m = ENTRY.matcher(entry);
			String server = m.matches() ? normalise(m.group(1)) : null;
			if ( server == null ) throw new IllegalArgumentException(entry);
			servers.add(server);
		}
		return servers;
	}

	/** One way of writing each server, so that they can be compared, or null if it is not one. */
	private static String normalise(String authority) {
		if ( authority == null ) return null;
		String server;
		try {
			server = IDN.toASCII(authority).toLowerCase(Locale.ROOT);
		}
		catch ( IllegalArgumentException e ) {
			return null;
		}
		// The port https uses anyway
		if ( server.endsWith(":443") ) server = server.substring(0, server.length() - 4);
		return SERVER.matcher(server).matches() ? server : null;
	}

	/** Set up the preference for the servers the user adds. */
	static void setUp(EditTextPreference preference) {
		if ( preference == null ) return;
		preference.setOnBindEditTextListener(editText -> {
			editText.setInputType(InputType.TYPE_CLASS_TEXT
					| InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
			editText.setSelection(editText.length());
		});
		preference.setSummaryProvider(p -> {
			String saved = preference.getText();
			return TextUtils.isEmpty(saved)
					? preference.getContext().getString(R.string.prefJitsiServers_Summary)
					: saved.replace("\n", ", ");
		});
		preference.setOnPreferenceChangeListener((p, newValue) -> {
			try {
				preference.setText(TextUtils.join("\n", parse((String) newValue)));
			}
			catch ( IllegalArgumentException e ) {
				Toast.makeText(p.getContext(),
						p.getContext().getString(R.string.prefJitsiServers_Invalid, e.getMessage()),
						Toast.LENGTH_LONG).show();
			}
			// Either it has been saved already, tidied up, or it should not be
			return false;
		});
	}
}
