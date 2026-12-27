package com.procurement.rfqbiddingservice.service;

import com.procurement.rfqbiddingservice.domain.SourcingType;
import com.procurement.rfqbiddingservice.dto.*;
import com.procurement.rfqbiddingservice.entity.Bid;
import com.procurement.rfqbiddingservice.entity.BidRound;
import com.procurement.rfqbiddingservice.entity.RFQ;
import com.procurement.rfqbiddingservice.event.BidSubmittedEvent;
import com.procurement.rfqbiddingservice.event.RFQPublishedEvent;
import com.procurement.rfqbiddingservice.infrastructure.client.CategoryClient;
import com.procurement.rfqbiddingservice.infrastructure.client.ScoringClient;
import com.procurement.rfqbiddingservice.infrastructure.client.VendorClient;
import com.procurement.rfqbiddingservice.repository.BidRepository;
import com.procurement.rfqbiddingservice.repository.BidRoundRepository;
import com.procurement.rfqbiddingservice.repository.RFQRepository;
import com.procurement.rfqbiddingservice.repository.RFQSpecifications;
import com.procurement.rfqbiddingservice.tenant.TenantContext;
import com.procurement.rfqbiddingservice.workflow.BidStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.Session;
import org.hibernate.Filter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RFQService {
    
    private final RFQRepository rfqRepository;
    private final BidRepository bidRepository;
    private final BidRoundRepository bidRoundRepository;
    private final OutboxService outboxService;
    private final VendorClient vendorClient;
    private final CategoryClient categoryClient;
    private final ScoringClient scoringClient;

    @PersistenceContext
    private EntityManager entityManager;
    
    @Transactional
    public RFQResponse createRFQ(RFQRequest request, Long userId) {
        RFQ rfq = new RFQ();
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new IllegalStateException("Tenant context is required. Ensure request is authenticated.");
        }
        rfq.setTenantId(tenantId);
        rfq.setTitle(request.getTitle());
        rfq.setDescription(request.getDescription());
        rfq.setDeadline(request.getDeadline());
        rfq.setStatus("Open");
        rfq.setCreatedBy(userId);
        rfq.setCreatedAt(LocalDateTime.now());
        rfq.setEstimatedValue(request.getEstimatedValue());
        rfq.setCategoryId(request.getCategoryId());
        rfq.setExpectedQuantity(request.getExpectedQuantity());
        rfq.setRequisitionId(request.getRequisitionId());
        rfq.setSourcingType(SourcingType.normalize(request.getSourcingType()));
        boolean sealed = Boolean.TRUE.equals(request.getSealedBidding())
            && SourcingType.isAuction(rfq.getSourcingType());
        rfq.setSealedBidding(sealed);
        
        RFQ savedRFQ = rfqRepository.save(rfq);

        if (SourcingType.isAuction(savedRFQ.getSourcingType())) {
            openAuctionRound(savedRFQ, 1, savedRFQ.getDeadline());
        }

        // Collect emails of active vendors matching this RFQ's category for email notifications
        List<String> vendorEmails = resolveVendorEmailsForRFQ(tenantId, savedRFQ.getCategoryId());

        RFQPublishedEvent event = RFQPublishedEvent.builder()
            .tenantId(tenantId)
            .rfqId(savedRFQ.getRfqId())
            .requisitionId(savedRFQ.getRequisitionId())
            .title(savedRFQ.getTitle())
            .deadline(savedRFQ.getDeadline())
            .estimatedValue(savedRFQ.getEstimatedValue())
            .categoryId(savedRFQ.getCategoryId())
            .publishedAt(LocalDateTime.now())
            .vendorEmails(vendorEmails)
            .build();

        outboxService.enqueue("rfq.published", String.valueOf(savedRFQ.getRfqId()), event);
        log.info("RFQ created and published: {} (notifying {} vendor(s))", savedRFQ.getRfqId(), vendorEmails.size());

        return mapToRFQResponse(savedRFQ, 0); // newly created — no bids yet
    }
    
    @Transactional(readOnly = true)
    public PagedResponse<RFQResponse> getAllRFQs(
            int page,
            int size,
            String search,
            String status,
            String statuses,
            Long categoryId,
            String sourcingType,
            String sort) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isVendor = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().startsWith("ROLE_VENDOR"));

        String effectiveStatus = status;
        if (isVendor && !StringUtils.hasText(status) && !StringUtils.hasText(statuses)) {
            effectiveStatus = "Open";
        }

        Specification<RFQ> spec = RFQSpecifications.combine(
            search, effectiveStatus, statuses, categoryId, sourcingType);
        Page<RFQ> rfqPage = queryRfqs(
            spec, PageRequest.of(page, size, resolveRfqSort(sort)), isVendor);

        List<RFQ> rfqs = rfqPage.getContent();
        Map<Long, Integer> bidCounts = getBidCountMap(rfqs);
        List<RFQResponse> content = rfqs.stream()
            .map(rfq -> mapToRFQResponse(rfq, bidCounts.getOrDefault(rfq.getRfqId(), 0)))
            .collect(Collectors.toList());
        return PagedResponse.<RFQResponse>builder()
            .content(content).page(rfqPage.getNumber()).size(rfqPage.getSize())
            .totalElements(rfqPage.getTotalElements()).totalPages(rfqPage.getTotalPages())
            .last(rfqPage.isLast()).build();
    }

    private Page<RFQ> queryRfqs(Specification<RFQ> spec, PageRequest pageable, boolean bypassTenantFilter) {
        if (!bypassTenantFilter) {
            return rfqRepository.findAll(spec, pageable);
        }
        Session session = entityManager.unwrap(Session.class);
        Filter tenantFilter = session.getEnabledFilter("tenantFilter");
        if (tenantFilter != null) {
            session.disableFilter("tenantFilter");
        }
        try {
            return rfqRepository.findAll(spec, pageable);
        } finally {
            if (tenantFilter != null) {
                Long tenantId = TenantContext.getCurrentTenant();
                if (tenantId != null) {
                    session.enableFilter("tenantFilter").setParameter("tenantId", tenantId);
                }
            }
        }
    }

    private Sort resolveRfqSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        return switch (sort) {
            case "deadline-asc" -> Sort.by(Sort.Direction.ASC, "deadline");
            case "deadline-desc" -> Sort.by(Sort.Direction.DESC, "deadline");
            case "value-asc" -> Sort.by(Sort.Direction.ASC, "estimatedValue");
            case "value-desc" -> Sort.by(Sort.Direction.DESC, "estimatedValue");
            case "title-asc" -> Sort.by(Sort.Direction.ASC, "title");
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
    }

    @Transactional(readOnly = true)
    public List<RFQResponse> getRFQsByStatus(String status) {
        List<RFQ> rfqs = rfqRepository.findByStatus(status);
        Map<Long, Integer> bidCounts = getBidCountMap(rfqs);
        return rfqs.stream()
            .map(rfq -> mapToRFQResponse(rfq, bidCounts.getOrDefault(rfq.getRfqId(), 0)))
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public RFQResponse getRFQ(Long rfqId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isVendor = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().startsWith("ROLE_VENDOR"));
        RFQ rfq = isVendor
            ? rfqRepository.findByIdNative(rfqId).orElseThrow(() -> new RuntimeException("RFQ not found"))
            : rfqRepository.findById(rfqId).orElseThrow(() -> new RuntimeException("RFQ not found"));
        int bidCount = bidRepository.findByRfqId(rfqId).size();
        return mapToRFQResponse(rfq, bidCount);
    }

    /** Single query to get bid counts for all RFQs — eliminates N+1. */
    private Map<Long, Integer> getBidCountMap(List<RFQ> rfqs) {
        if (rfqs.isEmpty()) return Map.of();
        List<Long> rfqIds = rfqs.stream().map(RFQ::getRfqId).collect(Collectors.toList());
        Map<Long, Integer> counts = new java.util.HashMap<>();
        bidRepository.countBidsByRfqIds(rfqIds).forEach(row -> {
            Long id = ((Number) row.get("rfqId")).longValue();
            Integer count = ((Number) row.get("bidCount")).intValue();
            counts.put(id, count);
        });
        return counts;
    }
    
    @Transactional
    public RFQResponse updateRFQ(Long rfqId, RFQRequest request) {
        RFQ rfq = rfqRepository.findById(rfqId)
            .orElseThrow(() -> new RuntimeException("RFQ not found"));
        
        if (!"Open".equals(rfq.getStatus())) {
            throw new RuntimeException("Cannot update closed or awarded RFQ");
        }
        
        rfq.setTitle(request.getTitle());
        rfq.setDescription(request.getDescription());
        rfq.setDeadline(request.getDeadline());
        rfq.setEstimatedValue(request.getEstimatedValue());
        rfq.setCategoryId(request.getCategoryId());
        rfq.setExpectedQuantity(request.getExpectedQuantity());
        if (request.getRequisitionId() != null) {
            rfq.setRequisitionId(request.getRequisitionId());
        }
        if (request.getSourcingType() != null) {
            rfq.setSourcingType(SourcingType.normalize(request.getSourcingType()));
        }
        if (request.getSealedBidding() != null && SourcingType.isAuction(rfq.getSourcingType())) {
            rfq.setSealedBidding(Boolean.TRUE.equals(request.getSealedBidding()));
        }
        
        RFQ updatedRFQ = rfqRepository.save(rfq);
        log.info("RFQ updated: {}", rfqId);

        int bidCount = bidRepository.findByRfqId(rfqId).size();
        return mapToRFQResponse(updatedRFQ, bidCount);
    }

    @Transactional
    public RFQResponse closeRFQ(Long rfqId) {
        RFQ rfq = rfqRepository.findById(rfqId)
            .orElseThrow(() -> new RuntimeException("RFQ not found"));

        rfq.setStatus("Closed");
        RFQ closedRFQ = rfqRepository.save(rfq);
        bidRoundRepository.closeOpenRounds(rfqId);
        log.info("RFQ closed: {} (sealed prices revealed)", rfqId);

        int bidCount = bidRepository.findByRfqId(rfqId).size();
        return mapToRFQResponse(closedRFQ, bidCount);
    }

    /**
     * Close the current auction round (if any) and open the next one.
     * Re-opens a Closed RFQ so vendors can bid again. Does not award.
     */
    @Transactional
    public RFQResponse openNextAuctionRound(Long rfqId, OpenAuctionRoundRequest request) {
        RFQ rfq = rfqRepository.findById(rfqId)
            .orElseThrow(() -> new RuntimeException("RFQ not found"));
        if (!SourcingType.isAuction(rfq.getSourcingType())) {
            throw new RuntimeException("Only AUCTION sourcing events support multi-round bidding");
        }
        if ("Awarded".equals(rfq.getStatus()) || "Cancelled".equals(rfq.getStatus())) {
            throw new RuntimeException("Cannot open a new round on an " + rfq.getStatus() + " RFQ");
        }

        bidRoundRepository.closeOpenRounds(rfqId);
        int nextNumber = bidRoundRepository.findFirstByRfqIdOrderByRoundNumberDesc(rfqId)
            .map(r -> (r.getRoundNumber() != null ? r.getRoundNumber() : 0) + 1)
            .orElse(1);

        LocalDateTime closesAt = request != null && request.getClosesAt() != null
            ? request.getClosesAt()
            : (rfq.getDeadline() != null && rfq.getDeadline().isAfter(LocalDateTime.now())
                ? rfq.getDeadline()
                : LocalDateTime.now().plusDays(7));
        if (!closesAt.isAfter(LocalDateTime.now())) {
            throw new RuntimeException("New round closesAt must be in the future");
        }

        if (request != null && request.getSealedBidding() != null) {
            rfq.setSealedBidding(Boolean.TRUE.equals(request.getSealedBidding()));
        }
        rfq.setDeadline(closesAt);
        rfq.setStatus("Open");
        rfq = rfqRepository.save(rfq);
        openAuctionRound(rfq, nextNumber, closesAt);

        Map<String, Object> event = new java.util.HashMap<>();
        event.put("tenantId", rfq.getTenantId());
        event.put("rfqId", rfq.getRfqId());
        event.put("roundNumber", nextNumber);
        event.put("closesAt", closesAt.toString());
        event.put("sealedBidding", Boolean.TRUE.equals(rfq.getSealedBidding()));
        event.put("occurredAt", LocalDateTime.now().toString());
        outboxService.enqueue("rfq.round.opened", String.valueOf(rfqId), event);

        log.info("Opened auction round {} for RFQ {} (sealed={})", nextNumber, rfqId, rfq.getSealedBidding());
        int bidCount = bidRepository.findByRfqId(rfqId).size();
        return mapToRFQResponse(rfq, bidCount);
    }

    @Transactional
    public RFQResponse cancelRFQ(Long rfqId) {
        RFQ rfq = rfqRepository.findById(rfqId)
            .orElseThrow(() -> new RuntimeException("RFQ not found"));

        if ("Awarded".equals(rfq.getStatus())) {
            throw new RuntimeException("Cannot cancel an awarded RFQ");
        }
        if ("Cancelled".equals(rfq.getStatus())) {
            throw new RuntimeException("RFQ is already cancelled");
        }

        rfq.setStatus("Cancelled");
        RFQ cancelled = rfqRepository.save(rfq);
        bidRoundRepository.closeOpenRounds(rfqId);
        log.info("RFQ cancelled: {}", rfqId);

        int bidCount = bidRepository.findByRfqId(rfqId).size();
        return mapToRFQResponse(cancelled, bidCount);
    }

    @Transactional(readOnly = true)
    public BidResponse getWinningBid(Long rfqId) {
        return bidRepository.findByRfqId(rfqId).stream()
            .filter(b -> BidStatus.AWARDED.equals(b.getStatus()))
            .findFirst()
            .map(this::mapToBidResponse)
            .orElseThrow(() -> new RuntimeException("No awarded bid found for RFQ: " + rfqId));
    }
    
    @Retryable(
        retryFor = { CannotAcquireLockException.class, DeadlockLoserDataAccessException.class },
        maxAttempts = 3,
        backoff = @Backoff(delay = 100, multiplier = 2)
    )
    @Transactional
    public BidResponse submitBid(BidRequest request, Long userId) {
        // Pessimistic lock prevents accepting bids on a concurrently-closing RFQ.
        // Native query bypasses Hibernate tenant filter so vendors from a different
        // tenant can lock and bid on a buyer's RFQ.
        RFQ rfq = rfqRepository.findByIdForUpdateNative(request.getRfqId())
            .orElseThrow(() -> new RuntimeException("RFQ not found"));

        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId == null) {
            throw new IllegalStateException("Tenant context is required. Ensure request is authenticated.");
        }
        // Vendors may belong to a different tenant than the buyer who issued the RFQ.
        // We store the bid under the RFQ's own tenantId so the buyer can see it.

        if (!"Open".equals(rfq.getStatus())) {
            throw new RuntimeException("RFQ is not open for bidding");
        }

        if (LocalDateTime.now().isAfter(rfq.getDeadline())) {
            throw new RuntimeException("RFQ deadline has passed");
        }

        if (!SourcingType.isInfoOnly(rfq.getSourcingType())
                && (request.getBidAmount() == null || request.getBidAmount().compareTo(BigDecimal.ZERO) <= 0)) {
            throw new RuntimeException("Bid amount is required for " + SourcingType.normalize(rfq.getSourcingType()));
        }

        // Derive vendorId from the authenticated user's profile — never trust request body
        Long resolvedVendorId = null;
        if (userId != null) {
            try {
                Map<String, Object> vendorProfile = vendorClient.getVendorByUserId(userId);
                if (vendorProfile != null && vendorProfile.get("vendorId") != null) {
                    resolvedVendorId = ((Number) vendorProfile.get("vendorId")).longValue();
                }
            } catch (Exception e) {
                log.warn("Could not resolve vendor profile for userId {}: {}", userId, e.getMessage());
            }
        }
        if (resolvedVendorId == null) {
            // Fallback to request body only if profile lookup fails (e.g., buyer submitting on behalf)
            resolvedVendorId = request.getVendorId();
        }

        // Only verified vendors are allowed to place bids
        if (resolvedVendorId != null) {
            try {
                Map<String, Object> vendorData = vendorClient.getVendorById(resolvedVendorId);
                if (vendorData != null) {
                    Object complianceStatus = vendorData.get("complianceStatus");
                    if (!"Verified".equals(complianceStatus)) {
                        throw new RuntimeException(
                            "Only verified vendors may submit bids. Current status: " + complianceStatus +
                            ". Please complete verification before bidding.");
                    }
                }
            } catch (RuntimeException re) {
                throw re;
            } catch (Exception e) {
                log.warn("Could not verify vendor compliance status for vendorId {}: {}", resolvedVendorId, e.getMessage());
            }
        }

        BidRound activeRound = null;
        int revision = 1;
        if (SourcingType.isAuction(rfq.getSourcingType())) {
            activeRound = requireOpenAuctionRound(rfq);
            List<String> inactive = List.of(BidStatus.WITHDRAWN, BidStatus.REJECTED, BidStatus.AWARDED);
            List<Bid> prior = bidRepository.findByRfqIdAndVendorIdAndStatusNotInOrderBySubmittedAtDesc(
                request.getRfqId(), resolvedVendorId, inactive);
            if (!prior.isEmpty()) {
                Bid current = prior.get(0);
                if (request.getBidAmount() == null
                        || request.getBidAmount().compareTo(current.getBidAmount()) >= 0) {
                    throw new RuntimeException(
                        "Auction revise must be strictly lower than your current bid of "
                            + current.getBidAmount());
                }
                bidRepository.withdrawActiveBids(request.getRfqId(), resolvedVendorId);
                revision = (current.getRevisionNumber() != null ? current.getRevisionNumber() : 1) + 1;
            }
        }

        Bid bid = new Bid();
        bid.setTenantId(rfq.getTenantId()); // use buyer's tenantId so buyer can query this bid
        bid.setRfqId(request.getRfqId());
        bid.setVendorId(resolvedVendorId);
        bid.setBidAmount(request.getBidAmount());
        bid.setStatus(BidStatus.SUBMITTED);
        bid.setSubmittedAt(LocalDateTime.now());
        bid.setProposalText(request.getProposalText());
        bid.setDeliveryDays(request.getDeliveryDays());
        if (activeRound != null) {
            bid.setRoundId(activeRound.getRoundId());
            bid.setRevisionNumber(revision);
        } else {
            bid.setRevisionNumber(1);
        }

        Bid savedBid = bidRepository.save(bid);
        
        String vendorName = null;
        try {
            Map<String, Object> vendorData = vendorClient.getVendorById(savedBid.getVendorId());
            if (vendorData != null) vendorName = (String) vendorData.get("companyName");
        } catch (Exception e) {
            log.warn("Could not fetch vendor name for bid event: {}", e.getMessage());
        }
        BidSubmittedEvent event = BidSubmittedEvent.builder()
            .tenantId(tenantId)
            .bidId(savedBid.getBidId())
            .rfqId(savedBid.getRfqId())
            .vendorId(savedBid.getVendorId())
            .bidAmount(savedBid.getBidAmount())
            .submittedAt(savedBid.getSubmittedAt())
            .vendorName(vendorName)
            .rfqTitle(rfq.getTitle())
            .build();
        
        outboxService.enqueue("bid.submitted", String.valueOf(savedBid.getBidId()), event);
        log.info("Bid submitted: {} for RFQ: {}", savedBid.getBidId(), request.getRfqId());
        
        return mapToBidResponse(savedBid);
    }
    
    @Transactional(readOnly = true)
    public List<BidResponse> getBidsByRFQ(Long rfqId) {
        RFQ rfq = rfqRepository.findById(rfqId).orElse(null);
        boolean seal = pricesSealed(rfq);
        return bidRepository.findByRfqId(rfqId).stream()
            .map(b -> mapToBidResponse(b, seal))
            .collect(Collectors.toList());
    }

    /** Returns only the bids that belong to the given vendor for an RFQ — used when caller is a vendor role. */
    @Transactional(readOnly = true)
    public List<BidResponse> getBidsByRFQForVendor(Long rfqId, Long userId) {
        Long vendorId = null;
        try {
            Map<String, Object> vendorProfile = vendorClient.getVendorByUserId(userId);
            if (vendorProfile != null && vendorProfile.get("vendorId") != null) {
                vendorId = ((Number) vendorProfile.get("vendorId")).longValue();
            }
        } catch (Exception e) {
            log.warn("Could not resolve vendorId for bid visibility check, userId {}: {}", userId, e.getMessage());
        }
        if (vendorId == null) return List.of();
        // Vendor always sees own amounts even while sealed.
        return bidRepository.findByVendorIdAllTenants(vendorId).stream()
            .filter(b -> rfqId.equals(b.getRfqId()))
            .map(b -> mapToBidResponse(b, false))
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public BidResponse getBidById(Long bidId) {
        Bid bid = bidRepository.findById(bidId)
            .orElseThrow(() -> new RuntimeException("Bid not found: " + bidId));
        return mapToBidResponse(bid);
    }
    
    @Transactional(readOnly = true)
    public List<BidResponse> getBidsByVendor(Long vendorId) {
        // Use native query to find vendor's bids regardless of which buyer tenant the bid is stored in.
        return bidRepository.findByVendorIdAllTenants(vendorId).stream()
            .map(this::mapToBidResponse)
            .collect(Collectors.toList());
    }
    
    @Transactional
    public BidResponse evaluateBid(Long bidId) {
        Bid bid = bidRepository.findById(bidId)
            .orElseThrow(() -> new RuntimeException("Bid not found"));
        
        RFQ rfq = rfqRepository.findById(bid.getRfqId())
            .orElseThrow(() -> new RuntimeException("RFQ not found"));
        
        boolean rfqClosed = "Closed".equalsIgnoreCase(rfq.getStatus()) || "Awarded".equalsIgnoreCase(rfq.getStatus());
        if (!rfqClosed && LocalDateTime.now().isBefore(rfq.getDeadline())) {
            throw new RuntimeException("Cannot evaluate before deadline");
        }
        
        // Get all bids for this RFQ to calculate relative scores
        List<Bid> allBids = bidRepository.findByRfqId(bid.getRfqId());
        BigDecimal bidAmount = bid.getBidAmount();
        BigDecimal lowestBid = allBids.stream()
            .map(Bid::getBidAmount)
            .filter(Objects::nonNull)
            .min(BigDecimal::compareTo)
            .orElse(bidAmount != null ? bidAmount : BigDecimal.ONE);

        // Calculate scores
        // Cost score: (lowestBid / currentBid) * 100; 100 if no bid amount
        BigDecimal costScore;
        if (bidAmount == null || bidAmount.compareTo(BigDecimal.ZERO) == 0) {
            costScore = BigDecimal.valueOf(100);
        } else {
            costScore = lowestBid.divide(bidAmount, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
        }
        
        // Timeliness score based on delivery days (shorter is better)
        BigDecimal timelinessScore = BigDecimal.valueOf(100);
        if (bid.getDeliveryDays() != null && bid.getDeliveryDays() > 0) {
            timelinessScore = BigDecimal.valueOf(Math.max(0, 100 - bid.getDeliveryDays() * 2));
        }
        
        // Quality and responsiveness scores from vendor performance history
        BigDecimal qualityScore = bid.getQualityScore() != null ? bid.getQualityScore() : BigDecimal.valueOf(80);
        BigDecimal responsivenessScore = BigDecimal.valueOf(80);
        try {
            Map<String, Object> perf = scoringClient.getVendorPerformance(bid.getVendorId());
            if (perf != null) {
                Object qs = perf.get("qualityScore");
                Object rs = perf.get("responsivenessScore");
                if (qs != null) qualityScore = new BigDecimal(qs.toString());
                if (rs != null) responsivenessScore = new BigDecimal(rs.toString());
            }
        } catch (Exception ex) {
            log.warn("Could not fetch vendor performance for scoring, using defaults: {}", ex.getMessage());
        }
        
        // Weighted total score: Timeliness 35%, Quality 35%, Cost 20%, Responsiveness 10%
        BigDecimal totalScore = timelinessScore.multiply(BigDecimal.valueOf(0.35))
            .add(qualityScore.multiply(BigDecimal.valueOf(0.35)))
            .add(costScore.multiply(BigDecimal.valueOf(0.20)))
            .add(responsivenessScore.multiply(BigDecimal.valueOf(0.10)));
        
        bid.setQualityScore(qualityScore);
        bid.setTotalScore(totalScore);
        if (!BidStatus.AWARDED.equals(bid.getStatus()) && !BidStatus.REJECTED.equals(bid.getStatus())) {
            bid.setStatus(BidStatus.EVALUATED);
        }
        
        Bid evaluatedBid = bidRepository.save(bid);
        log.info("Bid evaluated: {} with score: {}", bidId, totalScore);
        
        return mapToBidResponse(evaluatedBid);
    }
    
    /** Evaluates all submitted bids for an RFQ in one call. Skips already-evaluated bids. */
    @Transactional
    public List<BidResponse> evaluateAllBids(Long rfqId) {
        return bidRepository.findByRfqId(rfqId).stream()
            .filter(b -> BidStatus.isEvaluable(b.getStatus()))
            .map(b -> evaluateBid(b.getBidId()))
            .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<BidResponse> getRankedBids(Long rfqId) {
        return bidRepository.findByRfqIdOrderByTotalScoreDesc(rfqId).stream()
            .filter(b -> !BidStatus.WITHDRAWN.equals(b.getStatus()))
            .map(this::mapToBidResponse)
            .collect(Collectors.toList());
    }

    /**
     * Reverse-auction leaderboard: lowest current (non-withdrawn) bid first.
     * One row per vendor — latest active revision only.
     * When sealed and still Open, amounts (and ranks) are redacted.
     */
    @Transactional(readOnly = true)
    public List<BidResponse> getRankedBidsByPrice(Long rfqId) {
        RFQ rfq = rfqRepository.findById(rfqId)
            .orElseThrow(() -> new RuntimeException("RFQ not found: " + rfqId));
        boolean seal = pricesSealed(rfq);

        List<String> inactive = List.of(BidStatus.WITHDRAWN, BidStatus.REJECTED);
        List<Bid> candidates = bidRepository.findByRfqIdAndStatusNotInOrderByBidAmountAsc(rfqId, inactive);
        java.util.LinkedHashMap<Long, Bid> byVendor = new java.util.LinkedHashMap<>();
        for (Bid b : candidates) {
            if (b.getVendorId() == null) continue;
            byVendor.putIfAbsent(b.getVendorId(), b);
        }
        List<BidResponse> ranked = new java.util.ArrayList<>();
        int rank = 1;
        for (Bid b : byVendor.values()) {
            BidResponse resp = mapToBidResponse(b, seal);
            if (!seal) {
                resp.setPriceRank(rank++);
            } else {
                resp.setPriceRank(null);
            }
            ranked.add(resp);
        }
        return ranked;
    }

    @Transactional(readOnly = true)
    public BidRoundResponse getCurrentRound(Long rfqId) {
        return bidRoundRepository.findFirstByRfqIdAndStatusOrderByRoundNumberDesc(rfqId, "OPEN")
            .or(() -> bidRoundRepository.findFirstByRfqIdOrderByRoundNumberDesc(rfqId))
            .map(this::mapToRoundResponse)
            .orElse(null);
    }

    @Retryable(
        retryFor = { CannotAcquireLockException.class, DeadlockLoserDataAccessException.class },
        maxAttempts = 3,
        backoff = @Backoff(delay = 100, multiplier = 2)
    )
    @Transactional
    public BidResponse awardBid(Long bidId) {
        Bid bid = bidRepository.findById(bidId)
            .orElseThrow(() -> new RuntimeException("Bid not found"));

        RFQ parent = rfqRepository.findById(bid.getRfqId())
            .orElseThrow(() -> new RuntimeException("RFQ not found"));
        if (SourcingType.isInfoOnly(parent.getSourcingType())) {
            throw new RuntimeException("RFI responses cannot be commercially awarded — close the RFI instead");
        }

        // Auto-evaluate any unevaluated bids before awarding so callers don't need a separate step
        boolean anyEvaluated = bidRepository.findByRfqId(bid.getRfqId()).stream()
            .anyMatch(b -> b.getTotalScore() != null);
        if (!anyEvaluated) {
            log.info("No evaluated bids found for RFQ {}; auto-evaluating before award", bid.getRfqId());
            evaluateAllBids(bid.getRfqId());
            // Re-fetch bid after evaluation so it has the updated totalScore
            bid = bidRepository.findById(bidId)
                .orElseThrow(() -> new RuntimeException("Bid not found"));
        }

        bid.setStatus(BidStatus.AWARDED);
        Bid awardedBid = bidRepository.save(bid);

        parent.setStatus("Awarded");
        rfqRepository.save(parent);
        bidRoundRepository.closeOpenRounds(bid.getRfqId());

        // Single bulk UPDATE instead of N individual saves
        bidRepository.rejectOtherBids(bid.getRfqId(), bidId);

        log.info("Bid awarded: {} for RFQ: {}", bidId, bid.getRfqId());
        return mapToBidResponse(awardedBid);
    }
    
    @Scheduled(cron = "0 */5 * * * *")
    @Transactional
    public void checkAndCloseExpiredRFQs() {
        List<RFQ> expiredRFQs = rfqRepository.findByStatusAndDeadlineBefore("Open", LocalDateTime.now());
        
        for (RFQ rfq : expiredRFQs) {
            rfq.setStatus("Closed");
            rfqRepository.save(rfq);
            bidRoundRepository.closeOpenRounds(rfq.getRfqId());
            log.info("RFQ auto-closed due to deadline: {}", rfq.getRfqId());
        }
    }

    private BidRound openAuctionRound(RFQ rfq, int roundNumber, LocalDateTime closesAt) {
        BidRound round = new BidRound();
        round.setTenantId(rfq.getTenantId());
        round.setRfqId(rfq.getRfqId());
        round.setRoundNumber(roundNumber);
        round.setOpensAt(LocalDateTime.now());
        round.setClosesAt(closesAt != null ? closesAt
            : (rfq.getDeadline() != null ? rfq.getDeadline() : LocalDateTime.now().plusDays(7)));
        round.setStatus("OPEN");
        BidRound saved = bidRoundRepository.save(round);
        log.info("Opened auction round {} for RFQ {}", roundNumber, rfq.getRfqId());
        return saved;
    }

    private boolean pricesSealed(RFQ rfq) {
        if (rfq == null) return false;
        if (!SourcingType.isAuction(rfq.getSourcingType())) return false;
        if (!Boolean.TRUE.equals(rfq.getSealedBidding())) return false;
        return "Open".equalsIgnoreCase(rfq.getStatus());
    }

    private BidRound requireOpenAuctionRound(RFQ rfq) {
        BidRound round = bidRoundRepository
            .findFirstByRfqIdAndStatusOrderByRoundNumberDesc(rfq.getRfqId(), "OPEN")
            .orElse(null);
        if (round == null) {
            throw new RuntimeException("No open auction round for this RFQ");
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(round.getOpensAt())) {
            throw new RuntimeException("Auction round has not opened yet");
        }
        if (now.isAfter(round.getClosesAt())) {
            round.setStatus("CLOSED");
            bidRoundRepository.save(round);
            throw new RuntimeException("Auction round has closed");
        }
        return round;
    }

    private BidRoundResponse mapToRoundResponse(BidRound round) {
        return BidRoundResponse.builder()
            .roundId(round.getRoundId())
            .rfqId(round.getRfqId())
            .roundNumber(round.getRoundNumber())
            .opensAt(round.getOpensAt())
            .closesAt(round.getClosesAt())
            .status(round.getStatus())
            .build();
    }
    
    /** Looks up emails of ACTIVE vendors for the given tenant, optionally filtered by category. */
    private List<String> resolveVendorEmailsForRFQ(Long tenantId, Long categoryId) {
        try {
            List<Long> vendorIds = vendorClient.getVendorIdsByTenantId(tenantId);
            if (vendorIds == null || vendorIds.isEmpty()) return List.of();
            List<Map<String, Object>> vendors = vendorClient.getVendorsByIds(vendorIds);
            if (vendors == null) return List.of();
            return vendors.stream()
                .filter(v -> {
                    Object status = v.get("complianceStatus");
                    if (status == null) return false;
                    String s = status.toString().toUpperCase();
                    return s.contains("ACTIVE") || s.contains("VERIFIED") || s.contains("APPROVED");
                })
                .filter(v -> {
                    if (categoryId == null) return true;
                    Object cat = v.get("categoryId");
                    return cat != null && Long.parseLong(cat.toString()) == categoryId;
                })
                .map(v -> {
                    Object email = v.get("email");
                    return email != null ? email.toString() : null;
                })
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("Could not resolve vendor emails for rfq notification (non-fatal): {}", e.getMessage());
            return List.of();
        }
    }

    private RFQResponse mapToRFQResponse(RFQ rfq, int bidCount) {
        String rfqNumber = "RFQ-" + String.format("%06d", rfq.getRfqId());
        String categoryName = categoryClient.getCategoryName(rfq.getCategoryId());
        BidRoundResponse currentRound = null;
        if (SourcingType.isAuction(rfq.getSourcingType())) {
            currentRound = getCurrentRound(rfq.getRfqId());
        }
        return RFQResponse.builder()
            .rfqId(rfq.getRfqId())
            .id(rfq.getRfqId())
            .rfqNumber(rfqNumber)
            .title(rfq.getTitle())
            .description(rfq.getDescription())
            .deadline(rfq.getDeadline())
            .status(rfq.getStatus())
            .createdBy(rfq.getCreatedBy())
            .createdAt(rfq.getCreatedAt())
            .estimatedValue(rfq.getEstimatedValue())
            .maxBudget(rfq.getEstimatedValue())
            .categoryId(rfq.getCategoryId())
            .categoryName(categoryName)
            .category(categoryName)
            .expectedQuantity(rfq.getExpectedQuantity())
            .bidCount(bidCount)
            .requisitionId(rfq.getRequisitionId())
            .sourcingType(rfq.getSourcingType() != null ? rfq.getSourcingType() : SourcingType.RFQ)
            .sealedBidding(Boolean.TRUE.equals(rfq.getSealedBidding()))
            .currentRound(currentRound)
            .build();
    }
    
    private BidResponse mapToBidResponse(Bid bid) {
        return mapToBidResponse(bid, false);
    }

    private BidResponse mapToBidResponse(Bid bid, boolean sealAmount) {
        String deliveryTime = bid.getDeliveryDays() != null ? bid.getDeliveryDays() + " days" : null;
        int scoreInt = bid.getTotalScore() != null ? bid.getTotalScore().intValue() : 0;
        String vendorName = vendorClient.getVendorName(bid.getVendorId());
        return BidResponse.builder()
            .bidId(bid.getBidId())
            .id(bid.getBidId())
            .rfqId(bid.getRfqId())
            .vendorId(bid.getVendorId())
            .vendorName(vendorName)
            .bidAmount(sealAmount ? null : bid.getBidAmount())
            .status(bid.getStatus())
            .submittedAt(bid.getSubmittedAt())
            .proposalText(bid.getProposalText())
            .deliveryDays(bid.getDeliveryDays())
            .deliveryTime(deliveryTime)
            .qualityScore(sealAmount ? null : bid.getQualityScore())
            .totalScore(sealAmount ? null : bid.getTotalScore())
            .score(sealAmount ? null : scoreInt)
            .roundId(bid.getRoundId())
            .revisionNumber(bid.getRevisionNumber())
            .amountSealed(sealAmount)
            .build();
    }
}


