package net.minecraft.client.gui.screens.inventory;

/** Package-private screen layout for Drift trade overlay positioning. */
public final class DriftContainerLayout {
    private DriftContainerLayout() {}

    public static int rightOf(AbstractContainerScreen<?> screen) {
        return screen.leftPos + screen.imageWidth + 12;
    }

    public static int top(AbstractContainerScreen<?> screen) {
        return screen.topPos + 6;
    }
}
