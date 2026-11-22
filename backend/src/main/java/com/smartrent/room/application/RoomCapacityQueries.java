package com.smartrent.room.application;
import java.util.*;
/** Read projection supplied by the owning tenancy module. */
public interface RoomCapacityQueries {
 Map<UUID,Integer> currentCounts(Collection<UUID> rooms);
 int requiredCapacity(UUID room);
}
