import { NativeModules } from 'react-native';

const { SystemCommandModule } = NativeModules;

export const SystemCommandEngine = {
  name: 'system_command',
  description: 'Execute phone system commands: dial, sms, open_app, web_search.',
  parameters: {
    type: 'object',
    properties: {
      action: { type: 'string', enum: ['dial', 'sms', 'open_app', 'web_search'] },
      phoneNumber: { type: 'string' },
      message: { type: 'string' },
      packageName: { type: 'string' },
      query: { type: 'string' },
    },
    required: ['action'],
  },
  async execute(args: any): Promise<string> {
    switch (args.action) {
      case 'dial':
        await SystemCommandModule.dialPhone(args.phoneNumber);
        return 'Dialer opened';
      case 'sms':
        await SystemCommandModule.sendSms(args.phoneNumber, args.message);
        return 'SMS composer opened';
      case 'open_app':
        await SystemCommandModule.openApp(args.packageName);
        return 'App opened';
      case 'web_search':
        await SystemCommandModule.webSearch(args.query);
        return 'Search opened';
      default:
        return 'Unknown action';
    }
  },
};