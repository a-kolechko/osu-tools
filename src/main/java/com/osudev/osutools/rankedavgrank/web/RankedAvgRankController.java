package com.osudev.osutools.rankedavgrank.web;

import com.osudev.osutools.rankedavgrank.model.Period;
import com.osudev.osutools.rankedavgrank.model.RankedAvgRankResult;
import com.osudev.osutools.rankedavgrank.service.RankedAvgRankService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class RankedAvgRankController {

    private final RankedAvgRankService service;

    public RankedAvgRankController(RankedAvgRankService service) {
        this.service = service;
    }

    @GetMapping("/ranked-avg-rank")
    public RankedAvgRankResult analyze(
            @RequestParam(defaultValue = "10006947") long userId,
            @RequestParam(defaultValue = "ALL") Period period) {
        return service.analyze(userId, period);
    }
}
