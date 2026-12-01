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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.davical.acal.R;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowToast;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.text.Spanned;
import android.text.style.URLSpan;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

@RunWith(RobolectricTestRunner.class)
public class LocationLinksTest {

	private Activity activity;
	private TextView text;
	private Button map;

	@Before
	public void setUp() {
		activity = Robolectric.buildActivity(Activity.class).get();
		text = new TextView(activity);
		map = new Button(activity);
	}

	private static List<String> links(String location) {
		Spanned s = LocationLinks.withLinks(location);
		List<String> urls = new ArrayList<String>();
		for ( URLSpan span : s.getSpans(0, s.length(), URLSpan.class) ) urls.add(span.getURL());
		return urls;
	}

	private static String place(String location) {
		return LocationLinks.placeIn(LocationLinks.withLinks(location));
	}

	private void clickLink() {
		Spanned s = (Spanned) text.getText();
		s.getSpans(0, s.length(), URLSpan.class)[0].onClick(text);
	}

	@Test
	public void findsLinksOfAnyScheme() {
		for ( String url : new String[] {
				"https://us02web.zoom.us/j/123456?pwd=aBc.1&x=y#z",
				"https://teams.microsoft.com/l/meetup-join/19%3ameeting_abc%40thread.v2/0?context=%7b%22Tid%22%7d",
				"HTTPS://Example.com/Room",
				"zoommtg://zoom.us/join?confno=123",
				"tel:+6441234567,,123#",
				"sip:room@example.com" } ) {
			assertEquals(Collections.singletonList(url), links(url));
			assertEquals("", place(url));
		}
	}

	@Test
	public void findsWebAddressesWithoutAScheme() {
		assertEquals(Collections.singletonList("https://meet.google.com/abc-defg-hij"), links("meet.google.com/abc-defg-hij"));
		assertEquals(Collections.singletonList("https://www.example.com"), links("www.example.com"));
		assertEquals(Collections.singletonList("https://jitsi.example.com:8443/Room"), links("jitsi.example.com:8443/Room"));
	}

	@Test
	public void ordinaryPlacesAreNotLinks() {
		for ( String location : new String[] {
				"12 St. John St, Wellington", "Room 4.12", "Bldg.A/3", "Hotel:Grand", "Tel: ask Bob",
				"bob@example.com", "Level 3/45 High St", "https://" } ) {
			assertEquals(location, Collections.emptyList(), links(location));
			assertEquals(location, place(location));
		}
	}

	@Test
	public void thingsOnTheDeviceAreNotLinks() {
		for ( String location : new String[] {
				"file:///sdcard/x", "FILE:///sdcard/x", "content://org.davical.acal/x", "javascript://x/%0aalert(1)",
				"intent://x#Intent;scheme=http;end", "android-app://org.example/x" } ) {
			assertEquals(location, Collections.emptyList(), links(location));
		}
	}

	@Test
	public void punctuationAroundALinkIsNotPartOfIt() {
		List<String> expected = Collections.singletonList("https://example.com/a");
		for ( String location : new String[] {
				"(https://example.com/a)", "<https://example.com/a>", "See https://example.com/a.",
				"[https://example.com/a];", "Room 4,https://example.com/a" } ) {
			assertEquals(location, expected, links(location));
		}
		assertEquals(Collections.singletonList("https://example.com/a_(b)"), links("https://example.com/a_(b)"));
	}

	@Test
	public void thePlaceIsWhatIsNotALink() {
		assertEquals("Room 4", place("Room 4, https://example.com/a"));
		assertEquals("Room 4", place("https://example.com/a; Room 4"));
		assertEquals("Room 4", place("Room 4 (https://example.com/a)"));
		assertEquals("", place("<https://example.com/a>"));
		assertEquals(Arrays.asList("https://example.com/a", "tel:123"), links("https://example.com/a or tel:123"));
	}

	@Test
	public void tappingALinkOpensItInTheAppForIt() {
		LocationLinks.show(text, map, "HTTPS://example.com/Room?a=b&c=d");
		assertEquals(View.GONE, map.getVisibility());
		assertNotNull(text.getMovementMethod());

		clickLink();

		Intent started = shadowOf(activity).getNextStartedActivity();
		assertEquals(Intent.ACTION_VIEW, started.getAction());
		assertEquals("https://example.com/Room?a=b&c=d", started.getDataString());
		assertTrue(started.hasCategory(Intent.CATEGORY_BROWSABLE));
		assertNull(started.getComponent());
	}

	@Test
	public void theMapButtonLooksForAllOfThePlace() {
		LocationLinks.show(text, map, "Smith & Sons #4, https://example.com/a");
		assertEquals(View.VISIBLE, map.getVisibility());

		map.performClick();

		Intent started = shadowOf(activity).getNextStartedActivity();
		assertEquals("geo:0,0?q=Smith%20%26%20Sons%20%234", started.getDataString());
	}

	@Test
	public void theMapButtonComesBackWhenALinkIsReplacedByAPlace() {
		LocationLinks.show(text, map, "https://example.com/a");
		LocationLinks.show(text, map, "Room 4");
		assertEquals(View.VISIBLE, map.getVisibility());
		assertEquals("Room 4", text.getText().toString());
	}

	@Test
	public void saysSoWhenNoAppCanOpenIt() {
		shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true);
		String message = activity.getString(R.string.NoAppToOpenLocation);

		LocationLinks.show(text, map, "Room 4, zoommtg://zoom.us/join");
		clickLink();
		assertEquals(message, ShadowToast.getTextOfLatestToast());

		ShadowToast.reset();
		map.performClick();
		assertEquals(message, ShadowToast.getTextOfLatestToast());
	}

	/** Install an app which opens links with this scheme, and have only installed apps be found. */
	private void install(String packageName, String scheme) throws Exception {
		shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true);
		ShadowPackageManager packages = shadowOf(RuntimeEnvironment.getApplication().getPackageManager());
		ComponentName name = new ComponentName(packageName, packageName + ".MainActivity");
		packages.addActivityIfNotPresent(name);
		IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
		filter.addCategory(Intent.CATEGORY_DEFAULT);
		filter.addCategory(Intent.CATEGORY_BROWSABLE);
		filter.addDataScheme(scheme);
		packages.addIntentFilterForActivity(name, filter);
	}

	@Test
	public void jitsiLinksOpenInTheJitsiApp() throws Exception {
		install("org.example.browser", "https");
		install("org.jitsi.meet", "org.jitsi.meet");

		for ( String location : new String[] {
				"https://meet.jit.si/MyRoom?jwt=a%2Bb#config.startWithAudioMuted=true",
				"meet.jit.si/MyRoom?jwt=a%2Bb#config.startWithAudioMuted=true" } ) {
			LocationLinks.show(text, map, location);
			clickLink();

			Intent started = shadowOf(activity).getNextStartedActivity();
			assertEquals("org.jitsi.meet://meet.jit.si/MyRoom?jwt=a%2Bb#config.startWithAudioMuted=true",
					started.getDataString());
			assertEquals("org.jitsi.meet", started.getPackage());
			assertTrue(started.hasCategory(Intent.CATEGORY_BROWSABLE));
			assertNull(shadowOf(activity).getNextStartedActivity());
		}
	}

	@Test
	public void jitsiLinksOpenAsUsualWithoutTheJitsiApp() throws Exception {
		install("org.example.browser", "https");
		// Another app which claims Jitsi's scheme is not given the link
		install("org.example.other", "org.jitsi.meet");

		LocationLinks.show(text, map, "https://meet.jit.si/MyRoom");
		clickLink();

		Intent started = shadowOf(activity).getNextStartedActivity();
		assertEquals("https://meet.jit.si/MyRoom", started.getDataString());
		assertNull(started.getPackage());
		assertNull(ShadowToast.getLatestToast());
	}

	@Test
	public void onlyLinksToJitsiServersAreForTheJitsiApp() {
		assertNotNull(LocationLinks.appIntent(activity, "HTTPS://Meet.Jit.Si/MyRoom"));
		for ( String url : new String[] {
				"https://example.com/meet.jit.si/MyRoom", "https://meet.jit.si.example.com/MyRoom",
				"https://meet.jit.si@example.com/MyRoom", "https://notmeet.jit.si/MyRoom",
				"ftp://meet.jit.si/MyRoom", "tel:123", "mailto:bob@meet.jit.si" } ) {
			assertNull(url, LocationLinks.appIntent(activity, url));
		}
	}
}
