package com.setabite.backend.influencer.service;

import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.filestorage.FileStorage;
import com.setabite.backend.influencer.dto.InfluencerDtos.ReelResponse;
import com.setabite.backend.influencer.dto.PhotoFile;
import com.setabite.backend.influencer.dto.PublicInfluencerDtos.DetailView;
import com.setabite.backend.influencer.dto.PublicInfluencerDtos.View;
import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.influencer.repository.InfluencerProfileRepository;
import com.setabite.backend.influencer.repository.InfluencerReelRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PublicInfluencerService {

    private final InfluencerProfileRepository profiles;
    private final InfluencerReelRepository reels;
    private final UserRepository userRepository;
    private final FileStorage storage;

    /** Sirf VERIFIED aur enabled influencers. Email/phone kabhi nahi dikhte. */
    @Transactional(readOnly = true)
    public PageResponse<View> list(String state, String city, String niche, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50),
                Sort.by(Sort.Order.desc("rankScore"), Sort.Order.desc("createdAt")));
        Page<InfluencerProfile> result = profiles.searchPublic(InfluencerStatus.VERIFIED,
                clean(state), clean(city), clean(niche).toLowerCase(Locale.ROOT), pageable);
        return toViews(result);
    }

    @Transactional(readOnly = true)
    public DetailView detail(UUID id) {
        InfluencerProfile p = findPublic(id);
        User user = userRepository.findById(p.getUserId()).orElse(null);
        return new DetailView(toView(p, user),
                reels.findByInfluencerIdOrderBySortOrderAscCreatedAtAsc(id).stream()
                        .map(r -> new ReelResponse(r.getId(), r.getUrl(), r.getSortOrder())).toList());
    }

    @Transactional(readOnly = true)
    public PhotoFile photo(UUID id) {
        InfluencerProfile p = findPublic(id);
        if (p.getPhotoKey() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NO_PHOTO", "Photo nahi hai");
        }
        return new PhotoFile(storage.read(p.getPhotoKey()), p.getPhotoContentType());
    }

    /** Page ke saare influencers ke users ek hi query mein (N+1 nahi). */
    public PageResponse<View> toViews(Page<InfluencerProfile> page) {
        Map<UUID, User> users = userRepository.findAllById(
                        page.getContent().stream().map(InfluencerProfile::getUserId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return PageResponse.of(page, page.getContent().stream()
                .map(p -> toView(p, users.get(p.getUserId()))).toList());
    }

    public View toView(InfluencerProfile p, User user) {
        String photoUrl = (p.getPhotoKey() == null || p.getPhotoUpdatedAt() == null) ? null
                : "/api/public/influencers/" + p.getId() + "/photo?v=" + p.getPhotoUpdatedAt().toEpochMilli();
        return new View(p.getId(), user == null ? null : user.getFullName(), p.getState(), p.getCity(),
                p.getNiche(), p.getLanguages(), p.getBio(), p.getFollowersCount(), p.getInstagramUsername(),
                p.getFeePerVideoPaise(), p.isAdminPick(), photoUrl);
    }

    private InfluencerProfile findPublic(UUID id) {
        return profiles.findPublicById(id, InfluencerStatus.VERIFIED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INFLUENCER_NOT_FOUND", "Influencer nahi mila"));
    }

    private String clean(String s) {
        return s == null ? "" : s.trim();
    }
}