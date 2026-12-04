package com.musicplayer.client.audio;

import java.io.IOException;
import java.io.InputStream;

/** A reopenable handle on a song's bytes, so decoders can look ahead (duration) and seek. */
public interface TrackSource {
	InputStream open() throws IOException;
}
