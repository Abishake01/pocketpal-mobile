import React from 'react';
import {View} from 'react-native';
import {EmptyState} from '../components/ui';
import {useTheme} from '../theme/ThemeProvider';

export const makePlaceholder = (title: string, body: string) => () => {
  const {colors} = useTheme();
  return (
    <View style={{flex: 1, justifyContent: 'center', backgroundColor: colors.bg}}>
      <EmptyState title={title} body={body} />
    </View>
  );
};
