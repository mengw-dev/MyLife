package cn.mengw21.mylife.module.yearprofile.highlight;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record YearHighlightSaveRequest(
    @NotNull @Pattern(regexp = "diary|event|photo") String type,
    @NotNull @Positive Long id
) {
}
