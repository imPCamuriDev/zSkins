package br.kon.impepodev.zskins.models;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkinData {
    private String skinOwner;
    private String value;
    private String signature;
}