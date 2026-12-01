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

import org.davical.acal.R;
import org.davical.acal.database.TestDatabase;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import androidx.preference.EditTextPreference;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

/** Adding a Jitsi server in the settings. */
@RunWith(AndroidJUnit4.class)
public class JitsiServersPreferenceTest {

	@Before
	public void setUp() throws Exception {
		TestDatabase.startWithNothing();
	}

	@Test
	public void serversAreTidiedUpSavedAndShown() {
		try ( ActivityScenario<AcalPreferences> scenario = ActivityScenario.launch(AcalPreferences.class) ) {
			scenario.onActivity(activity -> {
				String key = activity.getString(R.string.prefJitsiServers);
				PreferenceManager.getDefaultSharedPreferences(activity).edit().remove(key).commit();
			});
			scenario.recreate();
			scenario.onActivity(activity -> {
				AcalPreferencesFragment settings = (AcalPreferencesFragment)
						activity.getSupportFragmentManager().findFragmentById(R.id.preferences_container);
				EditTextPreference servers = settings.findPreference(activity.getString(R.string.prefJitsiServers));
				assertNotNull(servers);
				assertEquals(activity.getString(R.string.prefJitsiServers_Summary), servers.getSummary().toString());

				assertFalse(servers.callChangeListener("https://Jitsi.example.com/MyRoom, meet.example.org:8443"));
				assertEquals("jitsi.example.com\nmeet.example.org:8443", servers.getText());
				assertEquals("jitsi.example.com, meet.example.org:8443", servers.getSummary().toString());
				assertNotNull(LocationLinks.appIntent(activity, "https://jitsi.example.com/MyRoom"));

				// A mistake leaves what was there
				assertFalse(servers.callChangeListener("jitsi.example.com\nnonsense"));
				assertEquals("jitsi.example.com\nmeet.example.org:8443", servers.getText());

				assertFalse(servers.callChangeListener(""));
				assertEquals(activity.getString(R.string.prefJitsiServers_Summary), servers.getSummary().toString());
			});
		}
	}
}
