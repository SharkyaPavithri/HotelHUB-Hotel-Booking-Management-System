package com.hotelhub.repository;

import com.hotelhub.model.RoomImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RoomImageRepository extends JpaRepository<RoomImage, Long> {
    List<RoomImage> findByRoomRoomIdOrderBySortOrderAsc(Long roomId);

    void deleteByRoomRoomIdAndPrimaryImageTrue(Long roomId);
}
