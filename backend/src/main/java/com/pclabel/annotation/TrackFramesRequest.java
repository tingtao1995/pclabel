package com.pclabel.annotation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record TrackFramesRequest(@NotEmpty @Valid List<TrackFrame> frames, Boolean overwrite) {
}
