package com.hyperdata.proms.common.support;

import io.qameta.allure.listener.TestLifecycleListener;
import io.qameta.allure.model.Label;
import io.qameta.allure.model.TestResult;

/**
 * Automatically groups tests without an explicit {@code @Epic} annotation under the "Unit Tests"
 * epic in Allure Behaviors so unit and architecture tests do not clutter the root level.
 */
public class AllureDefaultEpicListener implements TestLifecycleListener {

    @Override
    public void beforeTestStop(TestResult result) {
        boolean hasEpic = result.getLabels()
            .stream()
            .anyMatch(label -> "epic".equals(label.getName()));
        if (!hasEpic) {
            result.getLabels().add(new Label().setName("epic").setValue("Unit Tests"));
        }
    }
}
