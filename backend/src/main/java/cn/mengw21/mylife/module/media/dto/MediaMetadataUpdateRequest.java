package cn.mengw21.mylife.module.media.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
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

    public void setDescription(String description) {
        this.description = description;
    }

    @JsonSetter("takenDate")
    public void setTakenDate(LocalDate takenDate) {
        this.takenDate = takenDate;
        this.takenDateSpecified = true;
    }
}
