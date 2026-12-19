package cn.mengw21.mylife.module.yearbook;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CoverSaveRequest(
    @NotBlank @Size(max = 24) @Pattern(regexp = "[^\\p{Cntrl}]+") String title,
    @Size(max = 48) @Pattern(regexp = "[^\\p{Cntrl}]*") String dedicationTitle,
    @NotNull @Size(max = 500) String dedication,
    @NotNull @PositiveOrZero Long expectedVersion
) {
}
