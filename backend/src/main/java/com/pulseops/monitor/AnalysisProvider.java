package com.pulseops.monitor;

interface AnalysisProvider {
    record Advice(String summary,String suggestions,String source) {}
    Advice analyze(String evidence) throws Exception;
}
