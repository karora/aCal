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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.davical.acal.R;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import android.content.Context;
import androidx.preference.PreferenceManager;

@RunWith(RobolectricTestRunner.class)
public class JitsiServersTest {

	private Context context;

	@Before
	public void setUp() {
		context = RuntimeEnvironment.getApplication();
	}

	private static List<String> parse(String entered) {
		return new ArrayList<String>(JitsiServers.parse(entered));
	}

	private void save(String servers) {
		PreferenceManager.getDefaultSharedPreferences(context).edit()
				.putString(context.getString(R.string.prefJitsiServers), servers).commit();
	}

	@Test
	public void acceptsServersHoweverTheyAreEntered() {
		assertEquals(Arrays.asList("jitsi.example.com", "meet.example.org:8443", "video.example.net"),
				parse(" Jitsi.Example.com\nhttps://meet.example.org:8443/, https://video.example.net:443/MyRoom?jwt=a#b \n"
						+ "jitsi.example.com"));
		assertEquals(Arrays.asList("xn--bcher-kva.example"), parse("bücher.example"));
		assertTrue(parse(" \n ").isEmpty());
	}

	@Test
	public void refusesWhatIsNotAServer() {
		for ( String bad : new String[] { "jitsi", "ftp://jitsi.example.com", "me@jitsi.example.com",
				"jitsi.example.com:port", "jitsi..example.com", "*.example.com", "https://" } ) {
			IllegalArgumentException e = assertThrows(bad, IllegalArgumentException.class,
					() -> JitsiServers.parse("good.example.com\n" + bad));
			assertEquals(bad, e.getMessage());
		}
	}

	@Test
	public void linksToAnAddedServerAreForTheJitsiApp() {
		String link = "https://Jitsi.Example.com/team/MyRoom?jwt=x";
		assertNull(LocationLinks.appIntent(context, link));

		save("jitsi.example.com\nmeet.example.org:8443");

		assertEquals("org.jitsi.meet", LocationLinks.appIntent(context, link).getPackage());
		assertEquals("org.jitsi.meet://meet.example.org:8443/MyRoom",
				LocationLinks.appIntent(context, "https://meet.example.org:8443/MyRoom").getDataString());
		assertNotNull(LocationLinks.appIntent(context, "https://jitsi.example.com:443/MyRoom"));
		assertNotNull(LocationLinks.appIntent(context, "http://jitsi.example.com/MyRoom"));
		assertNotNull("Still for the usual servers", LocationLinks.appIntent(context, "https://meet.jit.si/MyRoom"));
	}

	@Test
	public void linksToAnythingElseAreNot() {
		save("jitsi.example.com\nmeet.example.org:8443");
		for ( String url : new String[] { "https://example.com/MyRoom", "https://sub.jitsi.example.com/MyRoom",
				"https://jitsi.example.com.example.net/MyRoom", "https://jitsi.example.com@example.net/MyRoom",
				"https://jitsi.example.com:8443/MyRoom", "https://meet.example.org/MyRoom",
				"http://meet.example.org:8443/MyRoom" } ) {
			assertNull(url, LocationLinks.appIntent(context, url));
		}
		assertFalse(JitsiServers.includes(context, null));
	}

	@Test
	public void removingAServerStopsItsLinksGoingToTheApp() {
		save("jitsi.example.com");
		save("");
		assertNull(LocationLinks.appIntent(context, "https://jitsi.example.com/MyRoom"));
	}
}
