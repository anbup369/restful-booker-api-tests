package com.herokuapp.restfulbooker.listeners;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.ITestContext;
import org.testng.ITestListener;
import org.testng.ITestResult;

/**
 * TestNG listener for structured execution logging.
 */
public class TestListener implements ITestListener {

    private static final Logger LOG = LogManager.getLogger(TestListener.class);

    @Override
    public void onStart(ITestContext context) {
        LOG.info("=== Starting Test Suite: {} ===", context.getName());
    }

    @Override
    public void onFinish(ITestContext context) {
        LOG.info("=== Finished Test Suite: {} | Passed: {} | Failed: {} | Skipped: {} ===",
                context.getName(),
                context.getPassedTests().size(),
                context.getFailedTests().size(),
                context.getSkippedTests().size());
    }

    @Override
    public void onTestStart(ITestResult result) {
        LOG.info("-> START: {}.{}", result.getTestClass().getRealClass().getSimpleName(), result.getMethod().getMethodName());
    }

    @Override
    public void onTestSuccess(ITestResult result) {
        LOG.info("<- PASS:  {}.{} ({} ms)",
                result.getTestClass().getRealClass().getSimpleName(),
                result.getMethod().getMethodName(),
                result.getEndMillis() - result.getStartMillis());
    }

    @Override
    public void onTestFailure(ITestResult result) {
        LOG.error("<- FAIL:  {}.{} - {}",
                result.getTestClass().getRealClass().getSimpleName(),
                result.getMethod().getMethodName(),
                result.getThrowable() != null ? result.getThrowable().getMessage() : "Unknown error");
    }

    @Override
    public void onTestSkipped(ITestResult result) {
        LOG.warn("<- SKIP:  {}.{}", result.getTestClass().getRealClass().getSimpleName(), result.getMethod().getMethodName());
    }
}
