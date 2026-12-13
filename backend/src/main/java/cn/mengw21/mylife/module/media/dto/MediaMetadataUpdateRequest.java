package cn.mengw21.mylife.module.media.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.time.LocalDate;

@Getter
public class MediaMetadataUpdateRequest {

    @Size(max = 500, message = "照片描述最长 500 字")
    private String description;
    private LocalDate takenDate;
    @JsonIgnore
    private boolean takenDateSpecified;
    @Valid
    private Snapshot expected;

    /** 旧客户端可省略整个快照。传了快照时，两项都必须出现，字段值可为空。 */
    public record Snapshot(
        @JsonProperty(required = true) @Size(max = 500) String description,
        @JsonProperty(required = true) LocalDate takenDate
    ) {
    }

    public void setExpected(Snapshot expected) {
        this.expected = expected;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    @JsonSetter("takenDate")
    public void setTakenDate(LocalDate takenDate) {
        this.takenDate = takenDate;
        this.takenDateSpecified = true;
    }
}
