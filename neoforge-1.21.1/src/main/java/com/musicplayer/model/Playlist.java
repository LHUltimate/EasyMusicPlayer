package com.musicplayer.model;

import java.util.ArrayList;
import java.util.List;

/** A named list of track ids. */
public final class Playlist {
	private String name = "";
	private List<String> tracks = new ArrayList<>();

	private Playlist() {
	}

	public Playlist(String name) {
		this.name = name;
	}

	public String name() {
		return name == null ? "" : name;
	}

	public List<String> tracks() {
		if (tracks == null) {
			tracks = new ArrayList<>();
		}
		return tracks;
	}

	public boolean add(String trackId) {
		if (trackId == null || tracks().contains(trackId)) {
			return false;
		}
		tracks().add(trackId);
		return true;
	}

	public void remove(String trackId) {
		tracks().remove(trackId);
	}

	public boolean contains(String trackId) {
		return tracks().contains(trackId);
	}

	public int size() {
		return tracks().size();
	}
}
