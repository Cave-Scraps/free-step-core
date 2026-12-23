package com.cavescraps.fscore.luggage.repository;

import com.cavescraps.fscore.luggage.entity.LuggagePiece;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LuggagePieceRepository extends JpaRepository<LuggagePiece, UUID> {

    List<LuggagePiece> findAllByLuggage_IdOrderByPieceNumberAsc(UUID luggageId);

    Optional<LuggagePiece> findByLuggage_IdAndPieceNumber(UUID luggageId, int pieceNumber);
}
