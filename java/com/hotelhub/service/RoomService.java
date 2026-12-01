package com.hotelhub.service;

import com.hotelhub.common.Roles;
import com.hotelhub.dto.Requests;
import com.hotelhub.exception.BookingConflictException;
import com.hotelhub.exception.ResourceNotFoundException;
import com.hotelhub.exception.ValidationException;
import com.hotelhub.model.Facility;
import com.hotelhub.model.Room;
import com.hotelhub.model.RoomImage;
import com.hotelhub.model.RoomType;
import com.hotelhub.repository.FacilityRepository;
import com.hotelhub.repository.RoomImageRepository;
import com.hotelhub.repository.RoomRepository;
import com.hotelhub.repository.RoomTypeRepository;
import com.hotelhub.security.CurrentUser;
import com.hotelhub.util.SriLankaRules;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RoomService {

    private static final Set<String> STATUSES = Set.of("Available", "Occupied", "Maintenance", "Unavailable");

    private final RoomRepository rooms;
    private final RoomTypeRepository types;
    private final FacilityRepository facilities;
    private final RoomImageRepository images;
    private final PolicyService policies;
    private final CurrentUser current;
    private final AuditService audit;
    private final FileStorage files;
    private final EntityManager entityManager;

    public RoomService(
            RoomRepository rooms,
            RoomTypeRepository types,
            FacilityRepository facilities,
            RoomImageRepository images,
            PolicyService policies,
            CurrentUser current,
            AuditService audit,
            FileStorage files,
            EntityManager entityManager) {
        this.rooms = rooms;
        this.types = types;
        this.facilities = facilities;
        this.images = images;
        this.policies = policies;
        this.current = current;
        this.audit = audit;
        this.files = files;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> search(
            LocalDate checkIn, LocalDate checkOut, Integer guests, Long roomTypeId,
            BigDecimal minPrice, BigDecimal maxPrice, String status) {
        if (checkIn != null || checkOut != null) {
            String stay = SriLankaRules.stayError(checkIn, checkOut, policies.advanceDays());
            if (!stay.isEmpty()) {
                throw new ValidationException(stay, Map.of("checkIn", stay));
            }
            List<Room> found = new ArrayList<>();
            for (Long id : rooms.searchAvailableIds(checkIn, checkOut, guests, roomTypeId, minPrice, maxPrice)) {
                rooms.findById(id).ifPresent(found::add);
            }
            found.sort(Comparator.comparing(Room::getPricePerNight).thenComparing(Room::getRoomNumber));
            return found.stream().map(room -> toView(room, checkIn, checkOut)).toList();
        }
        return rooms.search(status, roomTypeId, guests, minPrice, maxPrice).stream()
                .map(room -> toView(room, null, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(Long id, LocalDate checkIn, LocalDate checkOut) {
        Room room = require(id);
        if (checkIn != null || checkOut != null) {
            String stay = SriLankaRules.stayError(checkIn, checkOut, policies.advanceDays());
            if (!stay.isEmpty()) {
                throw new ValidationException(stay, Map.of("checkIn", stay));
            }
        }
        Map<String, Object> view = toView(room, checkIn, checkOut);
        if (checkIn != null && checkOut != null) {
            boolean blocked = "Maintenance".equals(room.getStatus()) || "Unavailable".equals(room.getStatus())
                    || rooms.countOverlaps(room.getRoomId(), -1L, checkIn, checkOut) > 0;
            view.put("available", !blocked);
        }
        view.put("images", room.getImages().stream().map(RoomImage::getImagePath).toList());
        return view;
    }

    @Transactional(readOnly = true)
    public List<RoomType> types() {
        return types.findAll();
    }

    @Transactional(readOnly = true)
    public List<Facility> facilities() {
        return facilities.findAll();
    }

    @Transactional
    public Map<String, Object> create(Requests.RoomWrite request) {
        current.requireAny(Roles.ADMINISTRATOR);
        Room room = new Room();
        apply(room, request, true);
        rooms.save(room);
        audit.record(current.account(), "CREATE", "Room", room.getRoomId(), room.getRoomNumber());
        return toView(room, null, null);
    }

    @Transactional
    public Map<String, Object> update(Long id, Requests.RoomWrite request) {
        current.requireAny(Roles.ADMINISTRATOR);
        Room room = require(id);
        apply(room, request, false);
        rooms.save(room);
        audit.record(current.account(), "UPDATE", "Room", room.getRoomId(), room.getRoomNumber());
        return toView(room, null, null);
    }

    @Transactional
    public Map<String, Object> updateStatus(Long id, String status) {
        current.requireAny(Roles.RECEPTION, Roles.MANAGER, Roles.ADMINISTRATOR);
        if (status == null || !STATUSES.contains(status)) {
            throw new ValidationException("Choose a room status.", Map.of("status", "Choose Available, Occupied, Maintenance, or Unavailable."));
        }
        Room room = require(id);
        room.setStatus(status);
        rooms.save(room);
        audit.record(current.account(), "STATUS", "Room", room.getRoomId(), status);
        return toView(room, null, null);
    }

    @Transactional
    public Map<String, Object> addImage(Long id, MultipartFile file) {
        current.requireAny(Roles.ADMINISTRATOR);
        Room room = require(id);
        for (RoomImage existing : room.getImages()) {
            if (existing.isPrimaryImage()) {
                existing.setPrimaryImage(false);
            }
        }
        entityManager.flush();
        RoomImage image = new RoomImage();
        image.setRoom(room);
        image.setImagePath(files.store(file, "room-" + room.getRoomNumber()));
        image.setPrimaryImage(room.getImages().isEmpty() || room.getImages().stream().noneMatch(RoomImage::isPrimaryImage));
        image.setSortOrder(room.getImages().size());
        images.save(image);
        room.getImages().add(image);
        return toView(room, null, null);
    }

    private void apply(Room room, Requests.RoomWrite request, boolean creating) {
        Map<String, String> errors = SriLankaRules.errors();
        put(errors, "roomNumber", SriLankaRules.roomNumberError(request.roomNumber()));
        put(errors, "pricePerNight", SriLankaRules.moneyError(request.pricePerNight(), false));
        if (request.capacity() == null || request.capacity() < 1) {
            errors.put("capacity", "Enter a capacity of at least 1.");
        }
        if (request.roomTypeId() == null) {
            errors.put("roomTypeId", "Choose a room type.");
        }
        String status = request.status() == null || request.status().isBlank() ? "Available" : request.status();
        if (!STATUSES.contains(status)) {
            errors.put("status", "Choose Available, Occupied, Maintenance, or Unavailable.");
        }
        if (creating && request.roomNumber() != null && rooms.existsByRoomNumber(request.roomNumber().trim())) {
            errors.put("roomNumber", "That room number is already in use.");
        }
        if (!creating && request.roomNumber() != null && !request.roomNumber().trim().equals(room.getRoomNumber())
                && rooms.existsByRoomNumber(request.roomNumber().trim())) {
            errors.put("roomNumber", "That room number is already in use.");
        }
        SriLankaRules.reject(errors);
        RoomType type = types.findById(request.roomTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("That room type was not found."));
        if (request.capacity() > type.getDefaultCapacity() + 2) {
            throw new ValidationException("Guest capacity is too high for this room type.",
                    Map.of("capacity", "Guest capacity is too high for this room type."));
        }
        room.setRoomType(type);
        room.setRoomNumber(request.roomNumber().trim());
        room.setDescription(request.description());
        room.setCapacity(request.capacity());
        room.setPricePerNight(request.pricePerNight());
        room.setStatus(status);
        if (request.facilityIds() != null) {
            Set<Facility> chosen = new LinkedHashSet<>();
            for (Long facilityId : request.facilityIds()) {
                chosen.add(facilities.findById(facilityId)
                        .orElseThrow(() -> new ResourceNotFoundException("A selected facility was not found.")));
            }
            room.setFacilities(chosen);
        }
    }

    public void ensureBookable(Room room, LocalDate checkIn, LocalDate checkOut, int guests, Long ignoreBookingId) {
        if ("Maintenance".equals(room.getStatus()) || "Unavailable".equals(room.getStatus())) {
            throw new BookingConflictException("Room is not available for booking");
        }
        if (guests > room.getCapacity()) {
            String guestsWord = room.getCapacity() == 1 ? "guest" : "guests";
            throw new ValidationException("This room sleeps " + room.getCapacity() + " " + guestsWord + ".",
                    Map.of("guestCount", "This room sleeps " + room.getCapacity() + " " + guestsWord + "."));
        }
        long ignore = ignoreBookingId == null ? -1L : ignoreBookingId;
        if (rooms.countOverlaps(room.getRoomId(), ignore, checkIn, checkOut) > 0) {
            throw new BookingConflictException("Room has an overlapping confirmed booking");
        }
    }

    Room require(Long id) {
        return rooms.findById(id).orElseThrow(() -> new ResourceNotFoundException("That room was not found."));
    }

    private Map<String, Object> toView(Room room, LocalDate checkIn, LocalDate checkOut) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("roomId", room.getRoomId());
        view.put("roomNumber", room.getRoomNumber());
        view.put("roomTypeId", room.getRoomType().getRoomTypeId());
        view.put("roomType", room.getRoomType().getTypeName());
        view.put("description", room.getDescription());
        view.put("capacity", room.getCapacity());
        view.put("pricePerNight", room.getPricePerNight());
        view.put("status", room.getStatus());
        view.put("facilities", room.getFacilities().stream().map(Facility::getFacilityName).sorted().toList());
        String image = room.getImages().stream().filter(RoomImage::isPrimaryImage).map(RoomImage::getImagePath).findFirst()
                .orElse(CatalogImages.room(room.getRoomNumber()));
        view.put("imageUrl", image);
        if (checkIn != null && checkOut != null) {
            long nights = SriLankaRules.nights(checkIn, checkOut);
            view.put("nights", nights);
            view.put("estimatedTotal", SriLankaRules.roomTotal(room.getPricePerNight(), checkIn, checkOut));
        }
        return view;
    }

    private static void put(Map<String, String> errors, String field, String message) {
        if (message != null && !message.isEmpty()) {
            errors.put(field, message);
        }
    }
}
