FROM eclipse-temurin:27@sha256:aa7488aba88894cbf34bd8f278353741e7382aaa8e53599a21b74dde45bf5351

LABEL maintainer="Simon Marquis <contact@simon-marquis.fr>"
LABEL description="A Docker image for Android devs."
LABEL version="1.0.0"

ARG CMD_LINE_VERSION=16111833
ARG ANDROID_VERSION=37.0
ARG ANDROID_BUILD_TOOLS_VERSION=37.0.0

ARG USERNAME=devcontainer
ARG USER_UID=1234
ARG USER_GID=$USER_UID

# Install dependencies
RUN apt-get update \
    && apt-get install -y --no-install-recommends git curl unzip \
    && rm -rf /var/lib/apt/lists/* /tmp/* /var/tmp/*

# Create user
RUN groupadd --gid $USER_GID $USERNAME \
    && useradd --uid $USER_UID --gid $USER_GID -m $USERNAME

# Switch user
USER $USERNAME

ENV HOME=/home/$USERNAME
ENV ANDROID_HOME=$HOME/android
ENV ANDROID_SDK_ROOT=$HOME/android
ENV PATH=$PATH:$ANDROID_HOME/tools:$ANDROID_HOME/tools/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin

# Install Android Command Line Tools
# https://developer.android.com/studio#command-line-tools-only
RUN curl https://dl.google.com/android/repository/commandlinetools-linux-${CMD_LINE_VERSION}_latest.zip -o /tmp/cmd-tools.zip \
    && unzip -d $ANDROID_HOME /tmp/cmd-tools.zip \
    && mv $ANDROID_HOME/cmdline-tools $ANDROID_HOME/latest \
    && mkdir $ANDROID_HOME/cmdline-tools \
    && mv $ANDROID_HOME/latest $ANDROID_HOME/cmdline-tools/latest

# Install Android SDKs
RUN yes | sdkmanager --licenses --sdk_root="$ANDROID_HOME" \
    && sdkmanager --install --sdk_root="$ANDROID_HOME" \
        "build-tools;${ANDROID_BUILD_TOOLS_VERSION}" \
        "platforms;android-${ANDROID_VERSION}" \
        "platform-tools" \
        "extras;android;m2repository" \
        "extras;google;m2repository" \
    && sdkmanager --update --sdk_root="$ANDROID_HOME" \
    && sdkmanager --list

WORKDIR $HOME

CMD ["/bin/bash"]
