package com.agrilink.service;

import com.agrilink.entity.admin.Settings;
import com.agrilink.exception.BadRequestException;
import com.agrilink.repository.SettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** The one set of platform settings. */
@Service
@RequiredArgsConstructor
public class SettingsService {

    private static final String ID = "platform";

    private final SettingsRepository settingsRepository;

    public Settings current() {
        return settingsRepository.findById(ID).orElseGet(() -> Settings.builder().id(ID).build());
    }

    public Settings save(Settings settings) {
        if (settings.getDeliveryCharge() < 0 || settings.getMaxRadius() <= 0
                || settings.getCommission() < 0 || settings.getCommission() > 100
                || settings.getGst() < 0 || settings.getGst() > 100) {
            throw new BadRequestException("Charges cannot be negative and percentages must be between 0 and 100.");
        }
        settings.setId(ID);
        return settingsRepository.save(settings);
    }
}
